package wallcrawl.elopenmike.com.core.ai

import com.google.common.truth.Truth.assertThat
import java.util.Locale
import org.junit.Test
import wallcrawl.elopenmike.com.core.model.AdaptationState
import wallcrawl.elopenmike.com.core.model.LedgerPolicyVersion
import wallcrawl.elopenmike.com.core.model.TrainingProgramState
import wallcrawl.elopenmike.com.core.model.TrainingProgramStatePolicyVersion
import wallcrawl.elopenmike.com.core.model.UserProfile
import wallcrawl.elopenmike.com.core.model.WeeklyDoseLedger
import wallcrawl.elopenmike.com.core.model.WorkoutGenerationContext

/**
 * The freshness digest has to move for every input that can make a displayed
 * recommendation wrong, and stay still for everything else. Both halves are load-bearing:
 * a digest that never moves silently starts stale plans, and one that moves for a display
 * language throws away valid ones.
 */
class RecommendationContextIdentityTest {
    @Test
    fun directFrequencyAndCanonicalSchedulingDatesZoneAndWindowChangeIdentity() {
        val original = context().copy(schedulingEvidence =
            wallcrawl.elopenmike.com.core.model.TrainingFrequencyRecencyEvidence(
                20_000, "UTC", mapOf("Chest" to listOf(19_996, 19_997))
            ))
        val changes = listOf(
            original.copy(userProfile = original.userProfile.copy(daysPerWeek = 6)),
            original.copy(trainingFrequencyDaysPerWeek = 6),
            original.copy(schedulingEvidence = wallcrawl.elopenmike.com.core.model.TrainingFrequencyRecencyEvidence(
                20_000, "UTC", mapOf("Chest" to listOf(19_996, 19_998))
            )),
            original.copy(schedulingEvidence = wallcrawl.elopenmike.com.core.model.TrainingFrequencyRecencyEvidence(
                20_001, "UTC", mapOf("Chest" to listOf(19_996, 19_997))
            )),
            original.copy(schedulingEvidence = wallcrawl.elopenmike.com.core.model.TrainingFrequencyRecencyEvidence(
                20_000, "Europe/Madrid", mapOf("Chest" to listOf(19_996, 19_997))
            ))
        )
        changes.forEach {
            assertThat(RecommendationContextIdentity.of(it)).isNotEqualTo(RecommendationContextIdentity.of(original))
        }
    }

    @Test
    fun identicalContexts_produceTheSameIdentity() {
        assertThat(RecommendationContextIdentity.of(context()))
            .isEqualTo(RecommendationContextIdentity.of(context()))
    }

    @Test
    fun aChangedProfileRevision_changesTheIdentity() {
        val edited = context().let { original ->
            original.copy(userProfile = original.userProfile.copy(revision = 9))
        }

        assertThat(RecommendationContextIdentity.of(edited))
            .isNotEqualTo(RecommendationContextIdentity.of(context()))
    }

    @Test
    fun newlyCompletedHistory_changesTheIdentity() {
        assertThat(RecommendationContextIdentity.of(context().copy(completedWorkoutCount = 4)))
            .isNotEqualTo(RecommendationContextIdentity.of(context()))
    }

    @Test
    fun aChangedCandidateSet_changesTheIdentity() {
        val narrowed = context().let { original ->
            original.copy(allowedExercises = original.allowedExercises.take(1))
        }

        assertThat(RecommendationContextIdentity.of(narrowed))
            .isNotEqualTo(RecommendationContextIdentity.of(context()))
    }

    @Test
    fun aReorderedCandidateSet_changesTheIdentity() {
        val reordered = context().let { original ->
            original.copy(allowedExercises = original.allowedExercises.reversed())
        }

        // Candidate order is an input to selection, so a different order is a different
        // context even when the same exercises are legal.
        assertThat(RecommendationContextIdentity.of(reordered))
            .isNotEqualTo(RecommendationContextIdentity.of(context()))
    }

    @Test
    fun aNewCatalogOrReviewPolicy_changesTheIdentity() {
        assertThat(RecommendationContextIdentity.of(context().copy(catalogVersion = "other")))
            .isNotEqualTo(RecommendationContextIdentity.of(context()))
        assertThat(RecommendationContextIdentity.of(context().copy(reviewPolicyVersion = 2)))
            .isNotEqualTo(RecommendationContextIdentity.of(context()))
    }

    @Test
    fun aCrossedWeekBoundary_changesTheIdentity() {
        val nextWeek = context(weekStartEpochDay = MONDAY_EPOCH_DAY + 7)

        assertThat(RecommendationContextIdentity.of(nextWeek))
            .isNotEqualTo(RecommendationContextIdentity.of(context()))
    }

    @Test
    fun aChangedTimeZone_changesTheIdentity() {
        val elsewhere = context(timeZoneId = "Europe/Madrid")

        assertThat(RecommendationContextIdentity.of(elsewhere))
            .isNotEqualTo(RecommendationContextIdentity.of(context()))
    }

    @Test
    fun aChangedAdaptationState_changesTheIdentity() {
        val returning = context(adaptationState = AdaptationState.RETURNING)

        assertThat(RecommendationContextIdentity.of(returning))
            .isNotEqualTo(RecommendationContextIdentity.of(context()))
    }

    @Test
    fun enablingTheReviewedPath_changesTheIdentity() {
        assertThat(RecommendationContextIdentity.of(context(withProgramState = false)))
            .isNotEqualTo(RecommendationContextIdentity.of(context()))
    }

    @Test
    fun aTranslatedExerciseNameDoesNotChangeTheIdentity() {
        val translated = context().let { original ->
            original.copy(
                allowedExercises = original.allowedExercises.map { exercise ->
                    exercise.copy(name = "Prensa de banca inclinada")
                }
            )
        }

        assertThat(RecommendationContextIdentity.of(translated))
            .isEqualTo(RecommendationContextIdentity.of(context()))
    }

    @Test
    fun theDefaultLocaleDoesNotChangeTheIdentity() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("es-MX"))
            val spanish = RecommendationContextIdentity.of(context())
            Locale.setDefault(Locale.ENGLISH)
            val english = RecommendationContextIdentity.of(context())

            assertThat(spanish).isEqualTo(english)
        } finally {
            Locale.setDefault(original)
        }
    }

    @Test
    fun acceptedAndPendingCandidates_produceDifferentIdentitiesWithoutLosingHistory() {
        // An accepted candidate is a candidate; a pending one never reaches the list at all,
        // so the two contexts can never be mistaken for the same one. Reviewed content and
        // policy travel with the catalog commit and the review-policy version, both of which
        // are hashed, and the completed-history count stays untouched by either.
        val aiAccepted = context(
            candidates = listOf(
                syntheticAiAcceptedExercise(id = "incline-press", directPrimaryMuscle = "Chest")
            )
        )
        val humanApproved = context(
            candidates = listOf(
                syntheticApprovedExercise(id = "incline-press", directPrimaryMuscle = "Chest")
            )
        )
        val pending = context(candidates = emptyList())

        assertThat(RecommendationContextIdentity.of(aiAccepted))
            .isNotEqualTo(RecommendationContextIdentity.of(humanApproved))
        assertThat(RecommendationContextIdentity.of(aiAccepted))
            .isNotEqualTo(RecommendationContextIdentity.of(pending))
        assertThat(RecommendationContextIdentity.of(aiAccepted.copy(catalogVersion = "later-commit")))
            .isNotEqualTo(RecommendationContextIdentity.of(aiAccepted))
        assertThat(RecommendationContextIdentity.of(aiAccepted.copy(reviewPolicyVersion = 2)))
            .isNotEqualTo(RecommendationContextIdentity.of(aiAccepted))
        assertThat(aiAccepted.completedWorkoutCount)
            .isEqualTo(humanApproved.completedWorkoutCount)
    }

    @Test
    fun changedAcceptedMetadataContent_changesTheIdentityWithoutChangingTheCatalogCommit() {
        val original = context(
            candidates = listOf(
                syntheticAiAcceptedExercise(id = "incline-press", directPrimaryMuscle = "Chest")
            )
        )
        val changed = original.copy(
            allowedExercises = listOf(
                syntheticAiAcceptedExercise(id = "incline-press", directPrimaryMuscle = "Back")
            )
        )

        assertThat(changed.catalogVersion).isEqualTo(original.catalogVersion)
        assertThat(RecommendationContextIdentity.of(changed))
            .isNotEqualTo(RecommendationContextIdentity.of(original))
    }

    @Test
    fun changedDumbbellRack_changesIdentity() {
        val base = context()
        val withRack = base.copy(
            userProfile = base.userProfile.copy(
                dumbbellRack = wallcrawl.elopenmike.com.core.model.DumbbellRack(
                    wallcrawl.elopenmike.com.core.model.WeightUnit.LBS, listOf(10.0, 15.0, 20.0)
                )
            )
        )
        val withDifferentRack = base.copy(
            userProfile = base.userProfile.copy(
                dumbbellRack = wallcrawl.elopenmike.com.core.model.DumbbellRack(
                    wallcrawl.elopenmike.com.core.model.WeightUnit.LBS, listOf(10.0, 15.0, 25.0)
                )
            )
        )
        assertThat(RecommendationContextIdentity.of(withRack))
            .isNotEqualTo(RecommendationContextIdentity.of(base))
        assertThat(RecommendationContextIdentity.of(withDifferentRack))
            .isNotEqualTo(RecommendationContextIdentity.of(withRack))
    }

    private fun context(
        weekStartEpochDay: Long = MONDAY_EPOCH_DAY,
        timeZoneId: String = "America/Mexico_City",
        adaptationState: AdaptationState = AdaptationState.UNCALIBRATED,
        withProgramState: Boolean = true,
        candidates: List<wallcrawl.elopenmike.com.core.model.Exercise> = listOf(
            syntheticApprovedExercise(id = "incline-press", directPrimaryMuscle = "Chest"),
            syntheticApprovedExercise(id = "seated-row", directPrimaryMuscle = "Back")
        )
    ): WorkoutGenerationContext = WorkoutGenerationContext(
        userProfile = UserProfile(id = "profile-under-test", revision = 3),
        completedWorkoutCount = 2,
        allowedExercises = candidates,
        catalogVersion = "catalog-commit",
        reviewPolicyVersion = 1,
        trainingProgramState = if (withProgramState) {
            TrainingProgramState(
                policyVersion = TrainingProgramStatePolicyVersion.PROGRAM_STATE_V1,
                adaptationState = adaptationState,
                weeklyLedger = WeeklyDoseLedger(
                    policyVersion = LedgerPolicyVersion.ORDINARY_PRIMARY_ONLY_V2,
                    weekStartEpochDay = weekStartEpochDay,
                    timeZoneId = timeZoneId,
                    catalogVersion = "catalog-commit",
                    reviewPolicyVersion = 1,
                    directPrimarySets = emptyMap(),
                    secondaryInvolvement = emptyMap(),
                    unattributedWorkSets = emptyMap()
                )
            )
        } else {
            null
        }
    )
}
