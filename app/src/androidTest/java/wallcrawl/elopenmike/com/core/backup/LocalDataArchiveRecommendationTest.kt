package wallcrawl.elopenmike.com.core.backup

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import wallcrawl.elopenmike.com.core.model.MuscleDoseAccounting
import wallcrawl.elopenmike.com.core.model.MovementCapabilityType
import wallcrawl.elopenmike.com.core.model.WorkoutRankingReason
import wallcrawl.elopenmike.com.core.model.WorkoutRankingReasonCode

/**
 * Archive format version 2 and its recommendation records.
 *
 * The load-bearing property is compatibility in both directions: a version 2 document
 * carries the records, and a version 1 document — the only kind any shipped build has ever
 * written — still restores exactly as it did before.
 */
@RunWith(AndroidJUnit4::class)
class LocalDataArchiveRecommendationTest {
    @Test
    fun mixedSchedulingAndRegressionReasonsAndOpaqueFutureVersionsRoundTrip() {
        val reasons = listOf(
            WorkoutRankingReason.SupportedRegressionPreference("supported", "source", MovementCapabilityType.FLOOR_TRANSITION),
            WorkoutRankingReason.TrainingFrequencyRecencyPreference("press", "fly", "Shoulders", 6, 3)
        )
        val codes = WorkoutRankingReasonCode.encode(reasons) + listOf(
            "TRAINING_FREQUENCY_RECENCY_V1", "PLANNER_GENERATION_V1:12", "TRAINING_FREQUENCY_RECENCY_V2.2"
        )
        val records = LocalDataArchiveFixtures.recommendationRecords().mapIndexed { index, record ->
            if (index == 0) record.copy(reasonCodes = codes) else record
        }
        val archive = LocalDataArchiveFixtures.archive(snapshot = LocalDataArchiveFixtures.snapshot(
            recommendationRecords = records
        ))
        val restored = LocalDataArchiveCodec.read(ByteArrayInputStream(archive.toBytes()))
        val stored = restored.snapshot.recommendationRecords.first { it.sessionId == records.first().sessionId }
        assertThat(stored.reasonCodes).isEqualTo(codes)
        assertThat(WorkoutRankingReasonCode.decode(stored.reasonCodes)).containsExactlyElementsIn(reasons).inOrder()
    }

    @Test
    fun theCurrentFormat_isVersionFifteenAndReadsEveryEarlierVersion() {
        assertThat(LocalDataArchiveFormat.ARCHIVE_VERSION).isEqualTo(15)
        assertThat(LocalDataArchiveFormat.SUPPORTED_ARCHIVE_VERSIONS.toList())
            .containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15)
            .inOrder()
    }

    @Test
    fun roundTrip_preservesEveryRecommendationField() {
        val original = LocalDataArchiveFixtures.archive()

        val restored = LocalDataArchiveCodec.read(ByteArrayInputStream(original.toBytes()))

        assertThat(restored.snapshot.recommendationRecords)
            .isEqualTo(original.snapshot.recommendationRecords)
        val repaired = restored.snapshot.recommendationRecords.single { it.outcome == "REPAIRED" }
        assertThat(repaired.reasonCodes).containsExactly("WEEKLY_ALLOWANCE_EXCEEDED")
        assertThat(repaired.doseAccounting).containsExactly(
            MuscleDoseAccounting("Back", completedSets = 0, proposedSets = 3, allowanceSets = null),
            MuscleDoseAccounting("Chest", completedSets = 4, proposedSets = 2, allowanceSets = 6)
        ).inOrder()
        // An absent allowance stays absent rather than becoming zero.
        assertThat(repaired.doseAccounting.single { it.muscle == "Back" }.allowanceSets).isNull()
    }

    @Test
    fun roundTrip_preservesStructuredSupportedRegressionReferences() {
        val reason = WorkoutRankingReason.SupportedRegressionPreference(
            preferredExerciseId = "supported-press",
            sourceExerciseId = "source-press",
            capability = MovementCapabilityType.FLOOR_TRANSITION
        )
        val records = LocalDataArchiveFixtures.recommendationRecords()
        val original = LocalDataArchiveFixtures.archive(
            snapshot = LocalDataArchiveFixtures.snapshot(
                recommendationRecords = records.mapIndexed { index, record ->
                    if (index == 0) {
                        record.copy(reasonCodes = WorkoutRankingReasonCode.encode(listOf(reason)))
                    } else {
                        record
                    }
                }
            )
        )

        val restored = LocalDataArchiveCodec.read(ByteArrayInputStream(original.toBytes()))
        val restoredReasonCodes = restored.snapshot.recommendationRecords
            .first { it.sessionId == records.first().sessionId }
            .reasonCodes

        assertThat(WorkoutRankingReasonCode.decode(restoredReasonCodes)).containsExactly(reason)
    }

    @Test
    fun roundTrip_preservesTheMaximumPlannerRankingProvenance() {
        val reasons = (0 until 6).flatMap { target ->
            (0 until 6).map { source ->
                WorkoutRankingReason.SupportedRegressionPreference(
                    preferredExerciseId = "target-$target",
                    sourceExerciseId = "source-$source",
                    capability = MovementCapabilityType.entries[
                        (target + source) % MovementCapabilityType.entries.size
                    ]
                )
            }

        }
        val records = LocalDataArchiveFixtures.recommendationRecords()
        val original = LocalDataArchiveFixtures.archive(
            snapshot = LocalDataArchiveFixtures.snapshot(
                recommendationRecords = records.mapIndexed { index, record ->
                    if (index == 0) {
                        record.copy(
                            reasonCodes = listOf("WEEKLY_ALLOWANCE_EXCEEDED") +
                                WorkoutRankingReasonCode.encode(reasons)
                        )
                    } else {
                        record
                    }
                }
            )
        )

        val restored = LocalDataArchiveCodec.read(ByteArrayInputStream(original.toBytes()))
        val restoredReasonCodes = restored.snapshot.recommendationRecords
            .first { it.sessionId == records.first().sessionId }
            .reasonCodes

        assertThat(restoredReasonCodes).hasSize(145)
        assertThat(WorkoutRankingReasonCode.decode(restoredReasonCodes))
            .containsExactlyElementsIn(reasons)
            .inOrder()
    }

    @Test
    fun malformedStructuredSupportedRegressionReferencesAreRefused() {
        val document = LocalDataArchiveFixtures
            .archive()
            .toBytes()
            .decodeToString()
            .replace(
                "\"reasonCodes\":[\"WEEKLY_ALLOWANCE_EXCEEDED\"]",
                "\"reasonCodes\":[\"SUPPORTED_REGRESSION_PREFERENCE_V1.0\"]"
            )

        val error = assertThrows(LocalDataArchiveException::class.java) {
            LocalDataArchiveCodec.read(ByteArrayInputStream(document.encodeToByteArray()))
        }

        assertThat(error.rejection).isEqualTo(ArchiveRejection.INVALID_VALUE)
    }

    @Test
    fun unknownCapabilityCannotHideIdenticalSupportedRegressionEndpoints() {
        val document = LocalDataArchiveFixtures
            .archive()
            .toBytes()
            .decodeToString()
            .replace(
                "\"reasonCodes\":[\"WEEKLY_ALLOWANCE_EXCEEDED\"]",
                "\"reasonCodes\":[" +
                    "\"SUPPORTED_REGRESSION_PREFERENCE_V1.0\"," +
                    "\"SUPPORTED_REGRESSION_PREFERENCE_V1.0.PREFERRED:same-exercise\"," +
                    "\"SUPPORTED_REGRESSION_PREFERENCE_V1.0.SOURCE:same-exercise\"," +
                    "\"SUPPORTED_REGRESSION_PREFERENCE_V1.0.CAPABILITY:FUTURE_CAPABILITY\"]"
            )

        val error = assertThrows(LocalDataArchiveException::class.java) {
            LocalDataArchiveCodec.read(ByteArrayInputStream(document.encodeToByteArray()))
        }

        assertThat(error.rejection).isEqualTo(ArchiveRejection.INVALID_VALUE)
    }

    @Test
    fun duplicateStructuredReasonsAreRefusedForKnownAndFutureCapabilities() {
        listOf("FLOOR_TRANSITION", "FUTURE_CAPABILITY").forEach { capability ->
            val document = LocalDataArchiveFixtures
                .archive()
                .toBytes()
                .decodeToString()
                .replace(
                    "\"reasonCodes\":[\"WEEKLY_ALLOWANCE_EXCEEDED\"]",
                    "\"reasonCodes\":[" +
                        "\"SUPPORTED_REGRESSION_PREFERENCE_V1.0\"," +
                        "\"SUPPORTED_REGRESSION_PREFERENCE_V1.0.PREFERRED:target\"," +
                        "\"SUPPORTED_REGRESSION_PREFERENCE_V1.0.SOURCE:source\"," +
                        "\"SUPPORTED_REGRESSION_PREFERENCE_V1.0.CAPABILITY:$capability\"," +
                        "\"SUPPORTED_REGRESSION_PREFERENCE_V1.1\"," +
                        "\"SUPPORTED_REGRESSION_PREFERENCE_V1.1.PREFERRED:target\"," +
                        "\"SUPPORTED_REGRESSION_PREFERENCE_V1.1.SOURCE:source\"," +
                        "\"SUPPORTED_REGRESSION_PREFERENCE_V1.1.CAPABILITY:$capability\"]"
                )

            val error = assertThrows(LocalDataArchiveException::class.java) {
                LocalDataArchiveCodec.read(ByteArrayInputStream(document.encodeToByteArray()))
            }

            assertThat(error.rejection).isEqualTo(ArchiveRejection.INVALID_VALUE)
        }
    }

    @Test
    fun aVersionOneArchive_stillReadsAndCarriesNoRecords() {
        val versionOne = LocalDataArchiveFixtures.archive(
            metadata = LocalDataArchiveFixtures.metadata(archiveVersion = 1),
            snapshot = LocalDataArchiveFixtures.snapshot(recommendationRecords = emptyList())
        )

        val restored = LocalDataArchiveCodec.read(ByteArrayInputStream(versionOne.toBytes()))

        assertThat(restored).isEqualTo(versionOne)
        assertThat(restored.snapshot.recommendationRecords).isEmpty()
        assertThat(restored.snapshot.sessions).isEqualTo(versionOne.snapshot.sessions)
    }

    @Test
    fun aVersionOneArchiveCarryingRecords_isRefusedRatherThanQuietlyUpgraded() {
        val document = LocalDataArchiveFixtures
            .archive(metadata = LocalDataArchiveFixtures.metadata(archiveVersion = 2))
            .toBytes()
            .decodeToString()
            .replace("\"archiveVersion\":2", "\"archiveVersion\":1")

        val error = assertThrows(LocalDataArchiveException::class.java) {
            LocalDataArchiveCodec.read(ByteArrayInputStream(document.encodeToByteArray()))
        }

        assertThat(error.rejection).isEqualTo(ArchiveRejection.MALFORMED)
    }

    @Test
    fun anArchiveFromANewerBuild_isStillRefused() {
        val currentVersion = LocalDataArchiveFormat.ARCHIVE_VERSION
        val document = LocalDataArchiveFixtures
            .archive()
            .toBytes()
            .decodeToString()
            .replace("\"archiveVersion\":$currentVersion", "\"archiveVersion\":${currentVersion + 1}")

        val error = assertThrows(LocalDataArchiveException::class.java) {
            LocalDataArchiveCodec.read(ByteArrayInputStream(document.encodeToByteArray()))
        }

        assertThat(error.rejection).isEqualTo(ArchiveRejection.UNSUPPORTED_VERSION)
    }

    @Test
    fun aRecordNamingAnUnknownSession_isRefusedBeforeAnythingIsWritten() {
        val archive = LocalDataArchiveFixtures.archive(
            snapshot = LocalDataArchiveFixtures.snapshot(
                recommendationRecords = LocalDataArchiveFixtures.recommendationRecords()
                    .map { it.copy(sessionId = "session-that-is-not-here") }
                    .take(1)
            )
        )

        val error = assertThrows(LocalDataArchiveException::class.java) {
            LocalDataArchiveCodec.read(ByteArrayInputStream(archive.toBytes()))
        }

        assertThat(error.rejection).isEqualTo(ArchiveRejection.INCONSISTENT)
    }

    @Test
    fun twoRecordsForOneSession_areRefused() {
        val record = LocalDataArchiveFixtures.recommendationRecords().first()
        val archive = LocalDataArchiveFixtures.archive(
            snapshot = LocalDataArchiveFixtures.snapshot(
                recommendationRecords = listOf(record, record.copy(outcome = "REPAIRED"))
            )
        )

        val error = assertThrows(LocalDataArchiveException::class.java) {
            LocalDataArchiveCodec.read(ByteArrayInputStream(archive.toBytes()))
        }

        assertThat(error.rejection).isEqualTo(ArchiveRejection.INCONSISTENT)
    }

    @Test
    fun aReasonCodeCarryingTheReservedSeparator_isRefused() {
        // Reason codes are persisted into a "|||"-joined column. Restoring "A|||B" would
        // read back as two codes the document never contained, so the archive refuses it
        // here rather than letting a value change meaning after a successful restore.
        // The domain constructor also rejects it, so exercise the import boundary using
        // an edited document rather than attempting to construct an invalid domain value.
        val document = LocalDataArchiveFixtures.archive().toBytes().decodeToString()
            .replace("\"reasonCodes\":[\"WEEKLY_ALLOWANCE_EXCEEDED\"]",
                "\"reasonCodes\":[\"WEEKLY|||ALLOWANCE_EXCEEDED\"]")

        val error = assertThrows(LocalDataArchiveException::class.java) {
            LocalDataArchiveCodec.read(ByteArrayInputStream(document.encodeToByteArray()))
        }

        assertThat(error.rejection).isEqualTo(ArchiveRejection.INVALID_VALUE)
    }

    @Test
    fun aBlankReasonCode_isRefusedBecauseTheJoinedColumnWouldDropIt() {
        // A blank code cannot be built in memory — RecommendationRecord refuses one — so the
        // only way it reaches a reader is an edited document, which is exactly the path that
        // has to reject it rather than restore a code the joined column would then drop.
        val document = LocalDataArchiveFixtures
            .archive()
            .toBytes()
            .decodeToString()
            .replace("\"reasonCodes\":[\"WEEKLY_ALLOWANCE_EXCEEDED\"]", "\"reasonCodes\":[\" \"]")

        val error = assertThrows(LocalDataArchiveException::class.java) {
            LocalDataArchiveCodec.read(ByteArrayInputStream(document.encodeToByteArray()))
        }

        assertThat(error.rejection).isEqualTo(ArchiveRejection.INVALID_VALUE)
    }

    @Test
    fun anEditedDoseAccountingPayload_isRefusedRatherThanPartlyUnderstood() {
        val document = LocalDataArchiveFixtures
            .archive()
            .toBytes()
            .decodeToString()
            .replace("Chest\\t4\\t2\\t6", "Chest\\t4\\t2")

        val error = assertThrows(LocalDataArchiveException::class.java) {
            LocalDataArchiveCodec.read(ByteArrayInputStream(document.encodeToByteArray()))
        }

        assertThat(error.rejection).isEqualTo(ArchiveRejection.INVALID_VALUE)
    }

    @Test
    fun anEditedRecord_isCaughtByTheChecksumLikeEveryOtherValue() {
        val document = LocalDataArchiveFixtures
            .archive()
            .toBytes()
            .decodeToString()
            .replace("\"outcome\":\"REPAIRED\"", "\"outcome\":\"VALID\"")

        val error = assertThrows(LocalDataArchiveException::class.java) {
            LocalDataArchiveCodec.read(ByteArrayInputStream(document.encodeToByteArray()))
        }

        assertThat(error.rejection).isEqualTo(ArchiveRejection.CHECKSUM_MISMATCH)
    }

    private fun LocalDataArchive.toBytes(): ByteArray {
        val output = ByteArrayOutputStream()
        LocalDataArchiveCodec.write(this) { output }
        return output.toByteArray()
    }
}
