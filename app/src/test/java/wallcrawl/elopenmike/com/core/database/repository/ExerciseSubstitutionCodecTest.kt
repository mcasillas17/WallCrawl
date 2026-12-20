package wallcrawl.elopenmike.com.core.database.repository

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test
import wallcrawl.elopenmike.com.core.model.EffortTarget
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.ExerciseSubstitutionProvenance
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.PrescriptionPurpose
import wallcrawl.elopenmike.com.core.model.RepRange
import wallcrawl.elopenmike.com.core.model.RestClass
import wallcrawl.elopenmike.com.core.model.RestTargetSource
import wallcrawl.elopenmike.com.core.model.SubstitutionPolicyVersion
import wallcrawl.elopenmike.com.core.model.SubstitutionReasonCode

class ExerciseSubstitutionCodecTest {

    @Test
    fun roundTripsEveryPrescriptionShapeDeterministically() {
        val cases = listOf(
            ExerciseSubstitutionProvenance(
                plannedExerciseId = "bicep-curl",
                plannedPrescription = ExercisePrescription(
                    exerciseType = ExerciseType.WEIGHT_REPS,
                    targetSets = 3,
                    repRange = RepRange(8, 12),
                    targetWeight = 22.5,
                    restSeconds = 60,
                    effortTarget = EffortTarget(1, 3),
                    restClass = RestClass.SHORT,
                    restTargetSource = RestTargetSource.PRODUCT_POLICY,
                    purpose = PrescriptionPurpose.ORDINARY
                ),
                policyVersion = SubstitutionPolicyVersion.REVIEWED_SUBSTITUTION_V1.name,
                reasonCodes = listOf(
                    SubstitutionReasonCode.APPROVED_SUBSTITUTION_EDGE.name,
                    SubstitutionReasonCode.SAME_PRIMARY_MUSCLE.name
                ),
                replacedWorkoutExerciseId = "orig-exercise-1",
                substitutedAtTimestamp = 1_735_689_600_000L
            ),
            ExerciseSubstitutionProvenance(
                plannedExerciseId = "banded-squat",
                plannedPrescription = ExercisePrescription(
                    exerciseType = ExerciseType.BODYWEIGHT_REPS,
                    targetSets = 2,
                    repRange = RepRange(10, 15),
                    restSeconds = 90,
                    holdSeconds = 3
                ),
                reasonCodes = emptyList(),
                replacedWorkoutExerciseId = null,
                substitutedAtTimestamp = 1_735_689_700_000L
            ),
            ExerciseSubstitutionProvenance(
                plannedExerciseId = "assisted-pull-up",
                plannedPrescription = ExercisePrescription(
                    exerciseType = ExerciseType.ASSISTED_BODYWEIGHT,
                    targetSets = 3,
                    repRange = RepRange(6, 10),
                    targetAssistanceWeight = 30.0,
                    restSeconds = 120
                ),
                reasonCodes = listOf(SubstitutionReasonCode.SUPPORTED_OPTION.name),
                substitutedAtTimestamp = 1_735_689_800_000L
            ),
            ExerciseSubstitutionProvenance(
                plannedExerciseId = "plank",
                plannedPrescription = ExercisePrescription(
                    exerciseType = ExerciseType.DURATION,
                    targetSets = 3,
                    targetDurationSeconds = 45,
                    restSeconds = 45
                ),
                substitutedAtTimestamp = 1_735_689_900_000L
            ),
            ExerciseSubstitutionProvenance(
                plannedExerciseId = "row-erg",
                plannedPrescription = ExercisePrescription(
                    exerciseType = ExerciseType.DISTANCE_DURATION,
                    targetSets = 1,
                    targetDurationSeconds = 600,
                    targetDistanceMeters = 2000.0,
                    restSeconds = 0
                ),
                substitutedAtTimestamp = 1_735_690_000_000L
            )
        )

        cases.forEach { original ->
            val encoded = ExerciseSubstitutionCodec.encode(original)
            val decoded = ExerciseSubstitutionCodec.decode(encoded)
            assertThat(decoded).isEqualTo(original)
            assertThat(ExerciseSubstitutionCodec.encode(decoded)).isEqualTo(encoded)
        }
    }

    @Test
    fun rejectsMalformedUnknownAndOutOfBoundsPayloads() {
        val valid = ExerciseSubstitutionCodec.encode(
            ExerciseSubstitutionProvenance(
                plannedExerciseId = "bicep-curl",
                plannedPrescription = ExercisePrescription(
                    exerciseType = ExerciseType.WEIGHT_REPS,
                    targetSets = 3,
                    repRange = RepRange(8, 12),
                    restSeconds = 60
                ),
                reasonCodes = listOf(SubstitutionReasonCode.APPROVED_SUBSTITUTION_EDGE.name),
                substitutedAtTimestamp = 1_735_689_600_000L
            )
        )

        val invalidPayloads = listOf(
            "",
            "[]",
            "{not-json",
            valid.replace("\"formatVersion\":1", "\"formatVersion\":2"),
            valid.replace("\"formatVersion\":1", "\"formatVersion\":\"1\""),
            valid.replace("\"substitutedAtTimestamp\":1735689600000", "\"substitutedAtTimestamp\":0"),
            valid.replace("\"reasonCodes\":[\"APPROVED_SUBSTITUTION_EDGE\"]", "\"reasonCodes\":[\"A|||B\"]"),
            valid.replace("}", ",\"extraField\":true}"),
            valid.replace("\"targetRepMax\":12,", ""),
            valid.replace("\"targetSets\":3", "\"targetSets\":99")
        )

        invalidPayloads.forEach { raw ->
            assertThrows(raw, IllegalArgumentException::class.java) {
                ExerciseSubstitutionCodec.decode(raw)
            }
        }
    }
}
