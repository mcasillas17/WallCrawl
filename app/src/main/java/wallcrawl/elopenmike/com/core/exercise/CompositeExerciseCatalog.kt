package wallcrawl.elopenmike.com.core.exercise

import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import wallcrawl.elopenmike.com.core.exercise.localization.ExerciseLocalization
import wallcrawl.elopenmike.com.core.exercise.localization.ExerciseLocalizationSource
import wallcrawl.elopenmike.com.core.model.CustomExercise
import wallcrawl.elopenmike.com.core.model.Exercise

/**
 * Composes the immutable bundled exercise catalog with local user-created custom exercises.
 *
 * Custom exercises live strictly under the `custom:<uuid>` namespace and never shadow bundled
 * IDs. Automatic planning, condition support, and reviewed weekly primary dose bypass this
 * composite catalog and read the bundled catalog directly.
 */
class CompositeExerciseCatalog(
    private val bundled: ExerciseCatalog,
    private val observeCustomExercises: () -> Flow<List<CustomExercise>>,
    private val getCustomExerciseById: suspend (String) -> CustomExercise?,
    private val localizationSource: ExerciseLocalizationSource? = null,
    private val searchDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ExerciseCatalog {

    override fun getAllExercises(): Flow<List<Exercise>> = combine(
        observeCustomExercises(),
        bundled.getAllExercises()
    ) { custom, bundledList ->
        val customExercises = custom
            .filterNot(CustomExercise::isDeleted)
            .sortedWith(compareBy<CustomExercise> { it.name.lowercase(Locale.ROOT) }.thenBy(CustomExercise::id))
            .map(CustomExercise::toExercise)
        customExercises + bundledList
    }

    override suspend fun getExerciseById(id: String): Exercise? {
        val trimmed = id.trim()
        return if (CustomExercise.isCustomId(trimmed)) {
            getCustomExerciseById(trimmed.lowercase(Locale.ROOT))
                ?.takeUnless(CustomExercise::isDeleted)
                ?.toExercise()
        } else {
            bundled.getExerciseById(id)
        }
    }

    override fun searchExercises(
        query: String,
        muscle: String?,
        equipment: String?
    ): Flow<List<Exercise>> {
        val normalizedMuscle = muscle?.trim()?.takeIf(String::isNotEmpty)
        val normalizedEquipment = equipment?.trim()?.takeIf(String::isNotEmpty)
        return combine(
            observeCustomExercises(),
            bundled.searchExercises(query = query, muscle = muscle, equipment = equipment)
        ) { custom, bundledMatches ->
            val activeCustom = custom
                .filterNot(CustomExercise::isDeleted)
                .sortedWith(compareBy<CustomExercise> { it.name.lowercase(Locale.ROOT) }.thenBy(CustomExercise::id))
                .map(CustomExercise::toExercise)
            val customMatches = if (activeCustom.isEmpty()) {
                emptyList()
            } else {
                val localization = localizationSource?.localization() ?: ExerciseLocalization.EMPTY
                ExerciseSearchIndex(activeCustom, localization)
                    .matching(query)
                    .filter { exercise ->
                        exercise.matchesMuscle(normalizedMuscle) &&
                            exercise.matchesEquipment(normalizedEquipment)
                    }
            }
            customMatches + bundledMatches
        }.flowOn(searchDispatcher)
    }

    override suspend fun getMuscleGroups(): List<String> {
        val bundledMuscles = bundled.getMuscleGroups()
        val customMuscles = observeCustomExercises().first()
            .filterNot(CustomExercise::isDeleted)
            .flatMap { it.primaryMuscles + it.secondaryMuscles }
        return (bundledMuscles + customMuscles)
            .distinctBy { it.lowercase(Locale.ROOT) }
            .sortedWith(String.CASE_INSENSITIVE_ORDER)
    }

    override suspend fun getEquipmentTypes(): List<String> {
        val bundledEquipment = bundled.getEquipmentTypes()
        val customEquipment = observeCustomExercises().first()
            .filterNot(CustomExercise::isDeleted)
            .flatMap(CustomExercise::listedEquipment)
        return (bundledEquipment + customEquipment)
            .distinctBy { it.lowercase(Locale.ROOT) }
            .sortedWith(String.CASE_INSENSITIVE_ORDER)
    }

    private fun Exercise.matchesMuscle(muscle: String?): Boolean =
        muscle == null || (primaryMuscles + secondaryMuscles).any { value ->
            value.equals(muscle, ignoreCase = true)
        }

    private fun Exercise.matchesEquipment(equipment: String?): Boolean =
        equipment == null || listedEquipment.any { value ->
            value.equals(equipment, ignoreCase = true)
        }
}
