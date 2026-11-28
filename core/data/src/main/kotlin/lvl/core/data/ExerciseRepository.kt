package lvl.core.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import lvl.core.data.db.ExerciseDao
import lvl.core.model.Equipment
import lvl.core.model.Exercise
import lvl.core.model.Muscle
import lvl.core.model.StatFeed
import lvl.core.model.Tracking

@Singleton
class ExerciseRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: ExerciseDao,
    private val settings: SettingsRepository,
) {
    fun observeAll(): Flow<List<Exercise>> = dao.observeAll().map { list -> list.map { it.toModel() } }

    suspend fun get(id: String): Exercise? = dao.get(id)?.toModel()

    suspend fun all(): List<Exercise> = dao.all().map { it.toModel() }

    /** Creates or edits a custom exercise. Returns its id. */
    suspend fun saveCustom(exercise: Exercise): String {
        val id = exercise.id.ifBlank { "custom:" + UUID.randomUUID() }
        dao.upsert(listOf(exercise.copy(id = id, custom = true).toEntity()))
        return id
    }

    /**
     * Loads the bundled catalogue into Room when it changed since the last load.
     * Upsert keeps ids stable, so history and routines that point at an exercise survive an update.
     */
    suspend fun seedCatalogue() {
        val text = context.assets.open(CATALOGUE).bufferedReader().use { it.readText() }
        val version = text.hashCode()
        // The table check covers a wiped database whose settings survived.
        if (settings.catalogueVersion() == version && dao.builtInCount() > 0) return
        val items = json.decodeFromString(ListSerializer(CatalogueEntry.serializer()), text)
        dao.upsert(items.map { it.toModel().toEntity() })
        settings.setCatalogueVersion(version)
    }

    @Serializable
    private data class CatalogueEntry(
        val id: String,
        val name: String,
        val equipment: Equipment,
        val primary: List<Muscle>,
        val secondary: List<Muscle>,
        val tracking: Tracking,
        val feeds: StatFeed,
        val description: String = "",
        val instructions: List<String> = emptyList(),
    ) {
        fun toModel() = Exercise(id, name, equipment, primary, secondary, tracking, feeds, description, instructions)
    }

    private companion object {
        const val CATALOGUE = "exercises.json"
    }
}
