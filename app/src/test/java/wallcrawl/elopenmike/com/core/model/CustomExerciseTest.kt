package wallcrawl.elopenmike.com.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test

class CustomExerciseTest {

    @Test
    fun validCustomExerciseProjectsToUnreviewedManualOnlyExercise() {
        ExerciseType.entries.forEach { type ->
            val custom = CustomExercise(
                id = CustomExercise.newId(),
                name = "Belt Squat",
                type = type,
                primaryMuscles = listOf(StandardMuscles.QUADS, StandardMuscles.GLUTES),
                secondaryMuscles = listOf(StandardMuscles.CORE),
                listedEquipment = listOf(StandardEquipment.MACHINE),
                setupNotes = "Narrow stance, full depth.",
                createdAtTimestamp = 1_000L,
                updatedAtTimestamp = 2_000L
            )

            assertThat(CustomExercise.isValidId(custom.id)).isTrue()
            assertThat(CustomExercise.isCustomId(custom.id)).isTrue()
            assertThat(custom.isDeleted).isFalse()

            val projected = custom.toExercise()
            assertThat(projected.id).isEqualTo(custom.id)
            assertThat(projected.isCustom).isTrue()
            assertThat(projected.name).isEqualTo("Belt Squat")
            assertThat(projected.type).isEqualTo(type)
            assertThat(projected.primaryMuscles).containsExactly(StandardMuscles.QUADS, StandardMuscles.GLUTES).inOrder()
            assertThat(projected.secondaryMuscles).containsExactly(StandardMuscles.CORE)
            assertThat(projected.listedEquipment).containsExactly(StandardEquipment.MACHINE)
            assertThat(projected.source).isNull()
            assertThat(projected.programming).isNull()
            assertThat(projected.reviewedMetadata).isNull()
            assertThat(projected.executionGuidance).isEqualTo("Narrow stance, full depth.")
        }
    }

    @Test
    fun customIdCannotCollideWithBundledCatalogNamespace() {
        val bundledPattern = Regex("[a-z0-9]+(?:-[a-z0-9]+)*")
        val id = CustomExercise.newId()
        assertThat(id).startsWith(CustomExercise.ID_PREFIX)
        assertThat(bundledPattern.matches(id)).isFalse()
        assertThat(CustomExercise.isCustomId("barbell-bench-press")).isFalse()
        assertThat(CustomExercise.isValidId("barbell-bench-press")).isFalse()
        assertThat(CustomExercise.isValidId("custom:not-a-uuid")).isFalse()
        assertThat(CustomExercise.isValidId("CUSTOM:550e8400-e29b-41d4-a716-446655440000")).isFalse()
    }

    @Test
    fun exerciseConstructorForbidsReviewedMetadataProgrammingAndSourceOnCustomIds() {
        val customId = CustomExercise.newId()
        val programming = ExerciseProgrammingMetadata(
            requiredEquipmentCombinations = listOf(listOf(StandardEquipment.BODYWEIGHT)),
            movementPattern = MovementPattern.SQUAT,
            difficulty = Difficulty.BEGINNER,
            mechanics = MechanicsType.COMPOUND,
            recommendedRepRange = RepRange(8, 12),
            fatigueScore = 2,
            progressionType = ProgressionType.REPETITIONS,
            coachingSummary = "Forbidden"
        )
        val reviewed = ReviewedExerciseMetadata(
            reviewState = ReviewState.APPROVED,
            directPrimaryMuscle = StandardMuscles.QUADS,
            descriptiveSecondaryMuscles = emptySet(),
            movementPattern = MovementPattern.SQUAT,
            complexity = ComplexityTier.FOUNDATIONAL,
            progressionFamily = "squat",
            prescriptionShape = PrescriptionShape.BODYWEIGHT_REPS,
            approvedRegressions = emptyList(),
            approvedSubstitutions = emptyList(),
            capabilityRequirements = emptySet(),
            supportRequirement = SupportRequirement.OPTIONAL_SUPPORT,
            impactLevel = ImpactLevel.NONE,
            equipmentAlternatives = listOf(listOf(StandardEquipment.BODYWEIGHT)),
            provenance = ReviewProvenance("reviewer", "source", 1_000L, 2, 1),
            clearedTrainingConstraints = emptySet()
        )
        val source = ExerciseSource(
            catalogId = "workout-guide",
            sourceId = "1",
            sourceSlug = "test",
            attribution = ExerciseAttribution("Creator", "https://example.com", "MIT", "https://example.com")
        )

        assertThrows(IllegalArgumentException::class.java) {
            Exercise(id = customId, name = "Bad", primaryMuscles = listOf(StandardMuscles.QUADS), type = ExerciseType.BODYWEIGHT_REPS, programming = programming)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Exercise(id = customId, name = "Bad", primaryMuscles = listOf(StandardMuscles.QUADS), type = ExerciseType.BODYWEIGHT_REPS, reviewedMetadata = reviewed)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Exercise(id = customId, name = "Bad", primaryMuscles = listOf(StandardMuscles.QUADS), type = ExerciseType.BODYWEIGHT_REPS, source = source)
        }
    }

    @Test
    fun domainInvariantsRejectMalformedFields() {
        val id = CustomExercise.newId()
        assertThrows(IllegalArgumentException::class.java) {
            CustomExercise(id = "barbell-squat", name = "Squat", type = ExerciseType.WEIGHT_REPS, primaryMuscles = listOf(StandardMuscles.QUADS))
        }
        assertThrows(IllegalArgumentException::class.java) {
            CustomExercise(id = id, name = "   ", type = ExerciseType.WEIGHT_REPS, primaryMuscles = listOf(StandardMuscles.QUADS))
        }
        assertThrows(IllegalArgumentException::class.java) {
            CustomExercise(id = id, name = "Bad\nName", type = ExerciseType.WEIGHT_REPS, primaryMuscles = listOf(StandardMuscles.QUADS))
        }
        assertThrows(IllegalArgumentException::class.java) {
            CustomExercise(id = id, name = "No Primary", type = ExerciseType.WEIGHT_REPS, primaryMuscles = emptyList())
        }
        assertThrows(IllegalArgumentException::class.java) {
            CustomExercise(
                id = id,
                name = "Overlap",
                type = ExerciseType.WEIGHT_REPS,
                primaryMuscles = listOf(StandardMuscles.CHEST),
                secondaryMuscles = listOf(StandardMuscles.CHEST)
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            CustomExercise(
                id = id,
                name = "Unknown Muscle",
                type = ExerciseType.WEIGHT_REPS,
                primaryMuscles = listOf("NotAMuscle")
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            CustomExercise(
                id = id,
                name = "Unknown Equipment",
                type = ExerciseType.WEIGHT_REPS,
                primaryMuscles = listOf(StandardMuscles.CHEST),
                listedEquipment = listOf("Laser Beam")
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            CustomExercise(
                id = id,
                name = "Bad Timestamps",
                type = ExerciseType.WEIGHT_REPS,
                primaryMuscles = listOf(StandardMuscles.CHEST),
                createdAtTimestamp = 2_000L,
                updatedAtTimestamp = 1_000L
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            CustomExercise(
                id = id,
                name = "Deleted Before Created",
                type = ExerciseType.WEIGHT_REPS,
                primaryMuscles = listOf(StandardMuscles.CHEST),
                createdAtTimestamp = 2_000L,
                updatedAtTimestamp = 2_000L,
                deletedAtTimestamp = 1_000L
            )
        }
    }
}
