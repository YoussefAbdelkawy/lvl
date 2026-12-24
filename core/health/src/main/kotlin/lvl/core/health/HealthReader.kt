package lvl.core.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import lvl.core.stats.ActivityDay

data class DaySteps(val date: LocalDate, val steps: Long)

data class Session(
    val start: Instant,
    val end: Instant,
    val exerciseType: Int,
    val title: String?,
    val source: String,
) {
    val minutes: Long get() = Duration.between(start, end).toMinutes()
}

data class DayHeartRate(val date: LocalDate, val avgBpm: Long, val maxBpm: Long, val samples: Int)

/**
 * One day's recovery: sleep that ended that morning (minutes asleep), average HRV (RMSSD, ms), resting heart rate.
 * [bedtimeMinute] is when the night's main sleep started, in minutes after noon the day before; [awakeMinutes] and
 * [deepRemMinutes] come from sleep stages and are null when the watch records none.
 */
data class DayRecovery(
    val date: LocalDate,
    val sleepMinutes: Int?,
    val hrvMs: Double?,
    val restingHr: Int?,
    val bedtimeMinute: Int? = null,
    val awakeMinutes: Int? = null,
    val deepRemMinutes: Int? = null,
)

data class HealthWeek(
    val steps: List<DaySteps>,
    val sessions: List<Session>,
    val heartRate: List<DayHeartRate>,
    val recovery: List<DayRecovery>,
    /** Package names that wrote the data, e.g. com.fitbit.FitbitMobile. */
    val sources: Set<String>,
)

sealed interface HealthAvailability {
    data object Available : HealthAvailability
    data object NeedsUpdate : HealthAvailability
    data object NotSupported : HealthAvailability
}

/**
 * Reads steps, exercise sessions and heart rate from Health Connect.
 * Reads every data origin, so a Fitbit (or any watch) that syncs into Health Connect shows up here.
 * Nothing read here ever leaves the phone.
 */
@Singleton
class HealthReader @Inject constructor(@ApplicationContext private val context: Context) {

    val permissions = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(SleepSessionRecord::class),
        HealthPermission.getReadPermission(HeartRateVariabilityRmssdRecord::class),
        HealthPermission.getReadPermission(RestingHeartRateRecord::class),
    )

    fun availability(): HealthAvailability = when (HealthConnectClient.getSdkStatus(context)) {
        HealthConnectClient.SDK_AVAILABLE -> HealthAvailability.Available
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthAvailability.NeedsUpdate
        else -> HealthAvailability.NotSupported
    }

    private val client by lazy { HealthConnectClient.getOrCreate(context) }

    suspend fun grantedPermissions(): Set<String> = client.permissionController.getGrantedPermissions()

    suspend fun readDays(days: Long, zone: ZoneId = ZoneId.systemDefault()): HealthWeek {
        val granted = grantedPermissions()
        val today = LocalDate.now(zone)
        val startDate = today.minusDays(days - 1)
        val startLocal = startDate.atStartOfDay()
        val endLocal = LocalDateTime.now(zone)
        val start = startLocal.atZone(zone).toInstant()
        val end = endLocal.atZone(zone).toInstant()
        val sources = mutableSetOf<String>()

        val steps = if (HealthPermission.getReadPermission(StepsRecord::class) in granted) {
            // Aggregation dedupes overlapping phone + watch step counts.
            client.aggregateGroupByPeriod(
                AggregateGroupByPeriodRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(startLocal, endLocal),
                    timeRangeSlicer = Period.ofDays(1),
                ),
            ).map {
                it.result.dataOrigins.forEach { o -> sources += o.packageName }
                DaySteps(it.startTime.toLocalDate(), it.result[StepsRecord.COUNT_TOTAL] ?: 0L)
            }
        } else emptyList()

        val sessions = if (HealthPermission.getReadPermission(ExerciseSessionRecord::class) in granted) {
            readAll<ExerciseSessionRecord>(start, end).map {
                sources += it.metadata.dataOrigin.packageName
                Session(it.startTime, it.endTime, it.exerciseType, it.title, it.metadata.dataOrigin.packageName)
            }
        } else emptyList()

        val heartRate = if (HealthPermission.getReadPermission(HeartRateRecord::class) in granted) {
            readAll<HeartRateRecord>(start, end)
                .onEach { sources += it.metadata.dataOrigin.packageName }
                .flatMap { it.samples }
                .groupBy { it.time.atZone(zone).toLocalDate() }
                .map { (date, s) ->
                    DayHeartRate(date, s.sumOf { it.beatsPerMinute } / s.size, s.maxOf { it.beatsPerMinute }, s.size)
                }
                .sortedBy { it.date }
        } else emptyList()

        // Sleep counts toward the day it ends on (the morning after), minus time marked awake or out of bed.
        val nights = if (HealthPermission.getReadPermission(SleepSessionRecord::class) in granted) {
            readAll<SleepSessionRecord>(start.minus(Duration.ofHours(18)), end)
                .onEach { sources += it.metadata.dataOrigin.packageName }
                .groupBy { it.endTime.atZone(zone).toLocalDate() }
                .filterKeys { it >= startDate }
        } else emptyMap()
        val sleep = nights.mapValues { (_, n) -> n.sumOf { asleepMinutes(it) }.toInt() }
        // Bedtime and stages come from the night's longest session, so a nap doesn't move your bedtime.
        val main = nights.mapValues { (_, n) -> n.maxBy { Duration.between(it.startTime, it.endTime) } }
        val bedtime = main.mapValues { (_, r) ->
            val t = r.startTime.atZone(zone).toLocalTime()
            (t.hour * 60 + t.minute + 12 * 60) % (24 * 60)
        }
        val awake = main.filterValues { it.stages.isNotEmpty() }.mapValues { (_, r) -> stageMinutes(r, AWAKE_STAGES).toInt() }
        val deepRem = main.filterValues { r -> r.stages.any { it.stage in DEEP_REM_STAGES } }
            .mapValues { (_, r) -> stageMinutes(r, DEEP_REM_STAGES).toInt() }
        val hrv = if (HealthPermission.getReadPermission(HeartRateVariabilityRmssdRecord::class) in granted) {
            readAll<HeartRateVariabilityRmssdRecord>(start, end)
                .onEach { sources += it.metadata.dataOrigin.packageName }
                .groupBy { it.time.atZone(zone).toLocalDate() }
                .mapValues { (_, r) -> r.map { it.heartRateVariabilityMillis }.average() }
        } else emptyMap()
        val resting = if (HealthPermission.getReadPermission(RestingHeartRateRecord::class) in granted) {
            readAll<RestingHeartRateRecord>(start, end)
                .onEach { sources += it.metadata.dataOrigin.packageName }
                .groupBy { it.time.atZone(zone).toLocalDate() }
                .mapValues { (_, r) -> r.minOf { it.beatsPerMinute }.toInt() }
        } else emptyMap()
        val recovery = (sleep.keys + hrv.keys + resting.keys).toSortedSet()
            .map { DayRecovery(it, sleep[it], hrv[it], resting[it], bedtime[it], awake[it], deepRem[it]) }

        return HealthWeek(steps, sessions, heartRate, recovery, sources)
    }

    /**
     * One summary per day for the stat engine: steps, minutes of cardio sessions (strength sessions are left out,
     * lvl logs those itself) and the average heart rate during those sessions.
     */
    suspend fun readActivity(days: Long, zone: ZoneId = ZoneId.systemDefault()): List<ActivityDay> {
        val week = readDays(days, zone)
        val cardio = week.sessions.filter { it.exerciseType !in STRENGTH_TYPES }
        val granted = grantedPermissions()
        val hrSamples = if (HealthPermission.getReadPermission(HeartRateRecord::class) in granted && cardio.isNotEmpty()) {
            readAll<HeartRateRecord>(cardio.minOf { it.start }, cardio.maxOf { it.end }).flatMap { it.samples }
        } else emptyList()
        val dates = (week.steps.map { it.date } + cardio.map { it.start.atZone(zone).toLocalDate() } + week.recovery.map { it.date }).toSortedSet()
        return dates.map { date ->
            val todays = cardio.filter { it.start.atZone(zone).toLocalDate() == date }
            val bpm = hrSamples.filter { h -> todays.any { h.time >= it.start && h.time <= it.end } }.map { it.beatsPerMinute }
            ActivityDay(
                day = date,
                steps = week.steps.firstOrNull { it.date == date }?.steps ?: 0,
                cardioMinutes = todays.sumOf { it.minutes }.toInt(),
                avgHeartRate = bpm.takeIf { it.isNotEmpty() }?.average()?.toInt(),
                sleepMinutes = week.recovery.firstOrNull { it.date == date }?.sleepMinutes,
                hrvMs = week.recovery.firstOrNull { it.date == date }?.hrvMs,
                restingHr = week.recovery.firstOrNull { it.date == date }?.restingHr,
                bedtimeMinute = week.recovery.firstOrNull { it.date == date }?.bedtimeMinute,
                awakeMinutes = week.recovery.firstOrNull { it.date == date }?.awakeMinutes,
                deepRemMinutes = week.recovery.firstOrNull { it.date == date }?.deepRemMinutes,
            )
        }
    }

    private fun asleepMinutes(r: SleepSessionRecord): Long {
        val total = Duration.between(r.startTime, r.endTime).toMinutes()
        return (total - stageMinutes(r, AWAKE_STAGES)).coerceAtLeast(0)
    }

    private fun stageMinutes(r: SleepSessionRecord, stages: Set<Int>): Long =
        r.stages.filter { it.stage in stages }.sumOf { Duration.between(it.startTime, it.endTime).toMinutes() }

    private companion object {
        val AWAKE_STAGES = setOf(SleepSessionRecord.STAGE_TYPE_AWAKE, SleepSessionRecord.STAGE_TYPE_OUT_OF_BED)
        val DEEP_REM_STAGES = setOf(SleepSessionRecord.STAGE_TYPE_DEEP, SleepSessionRecord.STAGE_TYPE_REM)
        val STRENGTH_TYPES = setOf(
            ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
            ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING,
            ExerciseSessionRecord.EXERCISE_TYPE_CALISTHENICS,
        )
    }

    private suspend inline fun <reified T : androidx.health.connect.client.records.Record> readAll(
        start: Instant,
        end: Instant,
    ): List<T> {
        val out = mutableListOf<T>()
        var token: String? = null
        do {
            val page = client.readRecords(
                ReadRecordsRequest(T::class, TimeRangeFilter.between(start, end), pageToken = token),
            )
            out += page.records
            token = page.pageToken
        } while (token != null)
        return out
    }
}
