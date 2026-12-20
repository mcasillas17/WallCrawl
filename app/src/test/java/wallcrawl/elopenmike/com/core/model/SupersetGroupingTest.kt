package wallcrawl.elopenmike.com.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test

class SupersetGroupingTest {

    @Test
    fun labelsFor_assignsSequentialLettersToContiguousMultiExerciseRunsOnly() {
        val labels = SupersetGrouping.labelsFor(
            listOf("g1", "g1", null, "solo", "g2", "g2", "g2", "g1")
        )

        assertThat(labels.map { it?.shortTag }).containsExactly(
            "A1", "A2", null, null, "B1", "B2", "B3", null
        ).inOrder()
    }

    @Test
    fun cleanupSingletonGroupIds_clearsIsolatedEntriesWhileKeepingContiguousRuns() {
        val cleaned = SupersetGrouping.cleanupSingletonGroupIds(
            listOf("g1", "g1", "solo", "g2", null, "g2")
        )

        assertThat(cleaned).containsExactly("g1", "g1", null, null, null, null).inOrder()
    }

    @Test
    fun requireValidGroupId_rejectsBlankControlCharsAndOversizedIds() {
        SupersetGrouping.requireValidGroupId(null)
        SupersetGrouping.requireValidGroupId("ss-1")
        SupersetGrouping.requireValidGroupId("a".repeat(SupersetGrouping.MAX_GROUP_ID_LENGTH))

        assertThrows(IllegalArgumentException::class.java) {
            SupersetGrouping.requireValidGroupId("")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SupersetGrouping.requireValidGroupId("   ")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SupersetGrouping.requireValidGroupId("bad\u001Fid")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SupersetGrouping.requireValidGroupId("a".repeat(SupersetGrouping.MAX_GROUP_ID_LENGTH + 1))
        }
    }

    @Test
    fun nextStepAfterCompletion_alternatesPairA1ToB1ThenRestThenA2() {
        val a = exercise("ex-a", 0, "ss-1", sets = listOf(set("a1", false), set("a2", false)))
        val b = exercise("ex-b", 1, "ss-1", sets = listOf(set("b1", false), set("b2", false)))

        // Round 1: A1 done -> jump straight to B1 without rest.
        val afterA1 = SupersetGrouping.nextStepAfterCompletion(listOf(a, b), completedExerciseIndex = 0, justResolvedSetId = "a1")
        assertThat(afterA1).isEqualTo(SupersetStepOutcome(nextExerciseIndex = 1, shouldStartRest = false))

        // Round 1: B1 done (after A1 resolved) -> rest starts and advance back to A2.
        val aAfter1 = a.copy(sets = listOf(set("a1", true), set("a2", false)))
        val afterB1 = SupersetGrouping.nextStepAfterCompletion(listOf(aAfter1, b), completedExerciseIndex = 1, justResolvedSetId = "b1")
        assertThat(afterB1).isEqualTo(SupersetStepOutcome(nextExerciseIndex = 0, shouldStartRest = true))

        // Round 2: A2 done -> jump straight to B2 without rest.
        val bAfter1 = b.copy(sets = listOf(set("b1", true), set("b2", false)))
        val afterA2 = SupersetGrouping.nextStepAfterCompletion(listOf(aAfter1, bAfter1), completedExerciseIndex = 0, justResolvedSetId = "a2")
        assertThat(afterA2).isEqualTo(SupersetStepOutcome(nextExerciseIndex = 1, shouldStartRest = false))

        // Round 2: B2 done (block finished) -> rest starts and stays on B.
        val aDone = a.copy(sets = listOf(set("a1", true), set("a2", true)))
        val afterB2 = SupersetGrouping.nextStepAfterCompletion(listOf(aDone, bAfter1), completedExerciseIndex = 1, justResolvedSetId = "b2")
        assertThat(afterB2).isEqualTo(SupersetStepOutcome(nextExerciseIndex = 1, shouldStartRest = true))
    }

    @Test
    fun nextStepAfterCompletion_handlesAsymmetricSetCountsAndStandaloneExercises() {
        val standalone = exercise("solo", 0, null, sets = listOf(set("s1", false)))
        assertThat(SupersetGrouping.nextStepAfterCompletion(listOf(standalone), 0, "s1")).isNull()

        // A has 2 sets, B has 1 set (already done): completing A's final set starts rest and stays on A.
        val a = exercise("ex-a", 0, "ss-1", sets = listOf(set("a1", true), set("a2", false)))
        val b = exercise("ex-b", 1, "ss-1", sets = listOf(set("b1", true)))
        val outcome = SupersetGrouping.nextStepAfterCompletion(listOf(a, b), 0, "a2")
        assertThat(outcome).isEqualTo(SupersetStepOutcome(nextExerciseIndex = 0, shouldStartRest = true))
    }

    private fun exercise(id: String, order: Int, groupId: String?, sets: List<WorkoutSet>) = WorkoutExercise(
        id = id,
        sessionId = "session-1",
        exerciseId = id,
        orderIndex = order,
        prescription = ExercisePrescription(
            exerciseType = ExerciseType.WEIGHT_REPS,
            targetSets = sets.size,
            repRange = RepRange(8, 12),
            restSeconds = 90
        ),
        sets = sets,
        supersetGroupId = groupId
    )

    private fun set(id: String, completed: Boolean) = WorkoutSet(
        id = id,
        workoutExerciseId = "ex",
        setNumber = 1,
        exerciseType = ExerciseType.WEIGHT_REPS,
        targetReps = 10,
        isCompleted = completed
    )
}
