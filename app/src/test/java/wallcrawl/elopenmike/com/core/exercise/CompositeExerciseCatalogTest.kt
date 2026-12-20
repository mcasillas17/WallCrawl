package wallcrawl.elopenmike.com.core.exercise

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import wallcrawl.elopenmike.com.core.exercise.localization.ExerciseLocalization
import wallcrawl.elopenmike.com.core.exercise.localization.ExerciseLocalizationSource
import wallcrawl.elopenmike.com.core.model.CustomExercise
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.StandardEquipment
import wallcrawl.elopenmike.com.core.model.StandardMuscles
import wallcrawl.elopenmike.com.core.ui.localization.ExerciseVocabulary

class CompositeExerciseCatalogTest {

    private val activeCustom = CustomExercise(
        id = CustomExercise.newId(),
        name = "Remo Meadows con barra",
        type = ExerciseType.WEIGHT_REPS,
        primaryMuscles = listOf(StandardMuscles.LATS, StandardMuscles.UPPER_BACK),
        secondaryMuscles = listOf(StandardMuscles.BICEPS),
        listedEquipment = listOf(StandardEquipment.BARBELL),
        setupNotes = "Usar landmine con agarre ancho.",
        createdAtTimestamp = 1_000L,
        updatedAtTimestamp = 1_000L
    )

    private val deletedCustom = CustomExercise(
        id = CustomExercise.newId(),
        name = "Retired Belt Squat",
        type = ExerciseType.WEIGHT_REPS,
        primaryMuscles = listOf(StandardMuscles.QUADS),
        listedEquipment = listOf(StandardEquipment.MACHINE),
        createdAtTimestamp = 1_000L,
        updatedAtTimestamp = 2_000L,
        deletedAtTimestamp = 2_000L
    )

    private val localization = ExerciseLocalization(
        languages = listOf("en", "es"),
        exercisesById = emptyMap(),
        musclesByCanonicalName = mapOf(
            StandardMuscles.LATS to mapOf("es" to "Dorsales"),
            StandardMuscles.UPPER_BACK to mapOf("es" to "Espalda alta")
        ),
        equipmentByCanonicalName = mapOf(
            StandardEquipment.BARBELL to mapOf("es" to "Barra")
        )
    )

    private val localizationSource = object : ExerciseLocalizationSource {
        override suspend fun localization(): ExerciseLocalization = localization
        override fun currentLocalization(): ExerciseLocalization = localization
    }

    @Test
    fun activeCustomExercisesComposeIntoBrowseSearchAndLookupWhileDeletedStayHidden() = runTest {
        val state = MutableStateFlow(listOf(activeCustom, deletedCustom))
        val bundled = InMemoryExerciseCatalog()
        val composite = CompositeExerciseCatalog(
            bundled = bundled,
            observeCustomExercises = { state },
            getCustomExerciseById = { id -> state.value.firstOrNull { it.id == id } },
            localizationSource = localizationSource
        )

        val all = composite.getAllExercises().first()
        assertThat(all.first().id).isEqualTo(activeCustom.id)
        assertThat(all.map { it.id }).doesNotContain(deletedCustom.id)
        assertThat(all).hasSize(1 + InMemoryExerciseCatalog.SAMPLE_EXERCISES.size)

        assertThat(composite.getExerciseById(activeCustom.id)?.name).isEqualTo(activeCustom.name)
        assertThat(composite.getExerciseById(deletedCustom.id)).isNull()
        assertThat(composite.getExerciseById("barbell-bench-press")?.name).isEqualTo("Barbell Bench Press")

        // Search by custom name, canonical English muscle, and localized Spanish muscle.
        assertThat(composite.searchExercises(query = "meadows").first().map { it.id })
            .containsExactly(activeCustom.id)
        assertThat(composite.searchExercises(query = "dorsales").first().map { it.id })
            .contains(activeCustom.id)
        assertThat(composite.searchExercises(muscle = StandardMuscles.UPPER_BACK, equipment = StandardEquipment.BARBELL).first().map { it.id })
            .containsExactly(activeCustom.id)
        assertThat(composite.getMuscleGroups()).contains(StandardMuscles.UPPER_BACK)
    }

    @Test
    fun vocabularyPreservesUserAuthoredLanguageAndNeverLeaksRawCustomUuids() {
        val spanish = ExerciseVocabulary(localization, "es")
        val english = ExerciseVocabulary(localization, "en")
        val projected = activeCustom.toExercise()

        assertThat(spanish.exerciseName(projected)).isEqualTo(activeCustom.name)
        assertThat(english.exerciseName(projected)).isEqualTo(activeCustom.name)
        assertThat(spanish.coachingSummary(projected)).isEqualTo(activeCustom.setupNotes)
        assertThat(spanish.hasUntranslatedCoachingSummary(projected)).isFalse()
        assertThat(english.hasUntranslatedCoachingSummary(projected)).isFalse()

        val unknownCustomId = CustomExercise.newId()
        assertThat(english.exerciseName(unknownCustomId)).isEqualTo("Custom exercise")
        assertThat(spanish.exerciseName(unknownCustomId)).isEqualTo("Ejercicio personalizado")
        assertThat(english.exerciseName(unknownCustomId, fallback = "Belt Squat")).isEqualTo("Belt Squat")
    }
}
