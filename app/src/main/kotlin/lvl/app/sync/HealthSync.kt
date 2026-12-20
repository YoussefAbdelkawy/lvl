package lvl.app.sync

import lvl.core.data.HunterRepository
import lvl.core.health.HealthAvailability
import lvl.core.health.HealthReader

/**
 * Copies the last 30 days of Health Connect into the event log. Shared by [HealthSyncWorker] and the foreground sync
 * in MainActivity: Health Connect only lets an app read in the background with an extra permission, so syncing while
 * the app is open is what makes health stats reliable.
 */
object HealthSync {
    /** 30 days: Health Connect lets an app read about a month back, and the base stats and HRV baselines need it. */
    const val DAYS = 30L

    /** True when there was something to read and it was read. Never throws. */
    suspend fun run(health: HealthReader, hunter: HunterRepository): Boolean = runCatching {
        if (health.availability() != HealthAvailability.Available) return false
        if (health.grantedPermissions().intersect(health.permissions).isEmpty()) return false
        hunter.sync(health.readActivity(DAYS))
        true
    }.getOrDefault(false)
}
