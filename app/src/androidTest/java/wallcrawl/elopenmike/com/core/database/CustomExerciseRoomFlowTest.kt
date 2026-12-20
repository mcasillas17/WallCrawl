package wallcrawl.elopenmike.com.core.database

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import wallcrawl.elopenmike.com.core.database.repository.CustomExerciseTypeLockedException
import wallcrawl.elopenmike.com.core.database.repository.OfflineCustomExerciseRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineProgressRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineUserProfileRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineWeeklyDoseLedgerRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineWorkoutHistoryRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineWorkoutRepository
import wallcrawl.elopenmike.com.core.database.repository.OfflineWorkoutTemplateRepository
import wallcrawl.elopenmike.com.core.exercise.BundledExerciseCatalog
import wallcrawl.elopenmike.com.core.exercise.CompositeExerciseCatalog
import wallcrawl.elopenmike.com.core.model.AnalyticsMetric
import wallcrawl.elopenmike.com.core.model.AnalyticsRange
import wallcrawl.elopenmike.com.core.model.AnalyticsScope
import wallcrawl.elopenmike.com.core.model.CustomExercise
import wallcrawl.elopenmike.com.core.model.ExercisePrescription
import wallcrawl.elopenmike.com.core.model.ExerciseType
import wallcrawl.elopenmike.com.core.model.LedgerOmissionReason
import wallcrawl.elopenmike.com.core.model.PlannedExercise
import wallcrawl.elopenmike.com.core.model.RepRange
import wallcrawl.elopenmike.com.core.model.SetPerformanceInput
import wallcrawl.elopenmike.com.core.model.StandardEquipment
import wallcrawl.elopenmike.com.core.model.StandardMuscles
import wallcrawl.elopenmike.com.core.model.UserProfile
import wallcrawl.elopenmike.com.core.model.WeightUnit
import wallcrawl.elopenmike.com.core.model.WorkoutTemplate

@RunWith(AndroidJUnit4::class)
class CustomExerciseRoomFlowTest {

    private lateinit var db: WallCrawlDatabase
    private val gate = Mutex()

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            WallCrawlDatabase::class.java
        ).build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun customExerciseLifecycleAcrossTemplatesWorkoutsHistoryChartsAndSoftDelete() = runBlocking<Unit> {
        val now = Instant.parse("2026-10-14T15:00:00Z").toEpochMilli()
        var clock = now
        val catalogSource = FakeCatalogSource(
            syntheticSnapshot(listOf(syntheticCatalogExercise("bench-press", StandardMuscles.CHEST)))
        )
        val customRepo = OfflineCustomExerciseRepository(db, gate, nowTimestamp = { now + 5_000L })
        val bundled = BundledExerciseCatalog(catalogSource)
        val composite = CompositeExerciseCatalog(
            bundled = bundled,
            observeCustomExercises = customRepo::observeActiveExercises,
            getCustomExerciseById = customRepo::getActiveExerciseById
        )
        val profileRepo = OfflineUserProfileRepository(db.userProfileDao(), gate)
        profileRepo.saveUserProfile(
            UserProfile(
                name = "Test Lifter",
                preferredUnit = WeightUnit.KG,
                onboardingCompleted = true,
                availableEquipment = StandardEquipment.FULL_GYM
            )
        )
        val profile = profileRepo.getProfileOnce()

        val templateRepo = OfflineWorkoutTemplateRepository(db.workoutTemplateDao(), composite, gate)
        val workoutRepo = OfflineWorkoutRepository(
            sessionDao = db.workoutSessionDao(),
            setDao = db.workoutSetDao(),
            localDataWriteGate = gate,
            exerciseCatalog = composite,
            nowTimestamp = { clock },
            currentZone = { ZoneOffset.UTC }
        )
        val historyRepo = OfflineWorkoutHistoryRepository(db, gate)
        val ledgerRepo = OfflineWeeklyDoseLedgerRepository(
            historyDao = db.completedWorkoutHistoryDao(),
            ledgerStateDao = db.weeklyDoseLedgerStateDao(),
            catalogSource = catalogSource
        )
        val progressRepo = OfflineProgressRepository(db, catalogSource, ledgerRepo, gate)

        // 1. Unused custom exercise allows changing type and hard-deletes cleanly.
        val unused = CustomExercise(
            id = CustomExercise.newId(),
            name = "Temporary Drill",
            type = ExerciseType.DURATION,
            primaryMuscles = listOf(StandardMuscles.CORE),
            createdAtTimestamp = now,
            updatedAtTimestamp = now
        )
        customRepo.saveCustomExercise(unused)
        customRepo.saveCustomExercise(unused.copy(type = ExerciseType.BODYWEIGHT_REPS, updatedAtTimestamp = now + 1), mustExist = true)
        assertThat(customRepo.getActiveExerciseById(unused.id)?.type).isEqualTo(ExerciseType.BODYWEIGHT_REPS)
        customRepo.deleteCustomExercise(unused.id)
        assertThat(customRepo.getExerciseIncludingDeleted(unused.id)).isNull()

        // 2. Active custom exercise used in a template and completed workout.
        val beltSquat = CustomExercise(
            id = CustomExercise.newId(),
            name = "Belt Squat",
            type = ExerciseType.WEIGHT_REPS,
            primaryMuscles = listOf(StandardMuscles.QUADS),
            secondaryMuscles = listOf(StandardMuscles.GLUTES),
            listedEquipment = listOf(StandardEquipment.MACHINE),
            setupNotes = "Narrow stance",
            createdAtTimestamp = now,
            updatedAtTimestamp = now
        )
        customRepo.saveCustomExercise(beltSquat)
        assertThat(composite.getExerciseById(beltSquat.id)?.name).isEqualTo("Belt Squat")

        val template = WorkoutTemplate(
            id = "tpl-custom-1",
            name = "Lower Custom",
            weightUnit = WeightUnit.KG,
            createdAtTimestamp = now,
            updatedAtTimestamp = now,
            exercises = listOf(
                PlannedExercise(
                    exerciseId = beltSquat.id,
                    prescription = ExercisePrescription(
                        exerciseType = ExerciseType.WEIGHT_REPS,
                        targetSets = 2,
                        repRange = RepRange(8, 10),
                        targetWeight = 100.0
                    )
                )
            )
        )
        templateRepo.saveTemplate(template)
        assertThat(templateRepo.getTemplate(template.id)?.exercises?.single()?.exerciseId).isEqualTo(beltSquat.id)

        // Tracking type is locked once referenced in a template/workout.
        assertThrows(CustomExerciseTypeLockedException::class.java) {
            runBlocking {
                customRepo.saveCustomExercise(
                    beltSquat.copy(type = ExerciseType.DURATION, updatedAtTimestamp = now + 10),
                    mustExist = true
                )
            }
        }

        // Start, log sets, and complete the manual workout.
        val session = workoutRepo.startWorkoutFromTemplate(template, profile)
        session.exercises.single().sets.forEachIndexed { idx, set ->
            workoutRepo.logSetCompletion(
                set.id,
                SetPerformanceInput(
                    reps = 10,
                    weight = 100.0 + idx * 5.0,
                    completedAtTimestamp = now + 1_000L + idx * 1_000L,
                    isCompleted = true
                )
            )
        }
        clock = now + 30_000L
        workoutRepo.completeWorkout(session.id, actualDurationMinutes = 25)

        // 3. Delete the logged custom exercise -> soft-deleted tombstone keeps historical readability!
        customRepo.deleteCustomExercise(beltSquat.id)
        assertThat(composite.getExerciseById(beltSquat.id)).isNull()
        assertThat(customRepo.getExerciseIncludingDeleted(beltSquat.id)?.isDeleted).isTrue()

        // Template editor can still load the template to remove the deleted row, while getTemplate() refuses start.
        assertThat(templateRepo.getTemplateForEditing(template.id)?.id).isEqualTo(template.id)
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { templateRepo.getTemplate(template.id) }
        }

        // History Detail still shows "Belt Squat" and flags it as deleted.
        val detail = requireNotNull(historyRepo.observeDetail(session.id).first())
        assertThat(detail.customExerciseNames[beltSquat.id]).isEqualTo("Belt Squat")
        assertThat(detail.deletedCustomExerciseIds).contains(beltSquat.id)

        // Per-exercise Progress Chart still resolves "Belt Squat" and builds performance series.
        val chart = requireNotNull(progressRepo.observeExerciseHistory(beltSquat.id) { Instant.ofEpochMilli(now + 60_000L) }.first())
        assertThat(chart.exerciseOptions).contains(beltSquat.id)
        assertThat(chart.catalogNames[beltSquat.id]).isEqualTo("Belt Squat")
        assertThat(chart.performance).hasSize(1)
        assertThat(chart.performance.single().observations.single().value).isEqualTo(105.0)

        // Progress Overview and Analytics omit custom sets from Reviewed Primary Dose as CUSTOM_EXERCISE!
        val overview = requireNotNull(progressRepo.observeProgress({ Instant.ofEpochMilli(now + 60_000L) }, ZoneOffset.UTC).first())
        assertThat(overview.reviewedDose.creditedWorkSets).isEqualTo(0)
        assertThat(overview.reviewedDose.unattributedWorkSets)
            .containsExactly(LedgerOmissionReason.CUSTOM_EXERCISE, 2)

        val analytics = requireNotNull(
            progressRepo.observeAnalytics(
                range = AnalyticsRange.WEEKS_4,
                scope = AnalyticsScope.Exercise(beltSquat.id),
                now = { Instant.ofEpochMilli(now + 60_000L) },
                zoneId = ZoneOffset.UTC
            ).first()
        )
        assertThat(analytics.catalogNames[beltSquat.id]).isEqualTo("Belt Squat")
        assertThat(analytics.analytics.series.getValue(AnalyticsMetric.COMPLETED_SETS).buckets.last().value).isEqualTo(2.0)
        assertThat(analytics.analytics.series.getValue(AnalyticsMetric.REVIEWED_PRIMARY_DOSE).buckets.last().value).isEqualTo(0.0)
        assertThat(analytics.analytics.unattributedWorkSets)
            .containsExactly(LedgerOmissionReason.CUSTOM_EXERCISE, 2)
    }
}
