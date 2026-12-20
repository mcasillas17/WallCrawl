package wallcrawl.elopenmike.com.core.backup

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalDataArchiveSupersetTest {

    @Test
    fun version14RoundTripsTemplateAndSessionSupersetGroupIds() {
        val base = LocalDataArchiveFixtures.snapshot()
        val withSupersetTemplates = base.templates.mapIndexed { idx, tpl ->
            if (idx == 0) tpl.copy(exercises = tpl.exercises.map { it.copy(supersetGroupId = "ss-upper") }) else tpl
        }
        val withSupersetSessions = base.sessions.mapIndexed { idx, session ->
            if (idx == 0) session.copy(exercises = session.exercises.map { it.copy(supersetGroupId = "ss-session") }) else session
        }
        val snapshot = base.copy(templates = withSupersetTemplates, sessions = withSupersetSessions)
        val archive = LocalDataArchive(
            metadata = LocalDataArchiveFixtures.metadata(archiveVersion = 14),
            snapshot = snapshot
        )

        val bytes = ByteArrayOutputStream().also { out ->
            LocalDataArchiveCodec.write(archive) { out }
        }.toByteArray()

        val restored = LocalDataArchiveCodec.read(bytes.inputStream())
        assertThat(restored.snapshot.templates[0].exercises.map { it.supersetGroupId })
            .containsExactly("ss-upper", "ss-upper")
        assertThat(restored.snapshot.sessions[0].exercises.map { it.supersetGroupId })
            .containsExactlyElementsIn(List(withSupersetSessions[0].exercises.size) { "ss-session" })
    }

    @Test
    fun version13RefusesWritingAndReadingSupersetGroupIds() {
        val base = LocalDataArchiveFixtures.snapshot()
        val withSuperset = base.copy(
            templates = base.templates.mapIndexed { idx, tpl ->
                if (idx == 0) tpl.copy(exercises = tpl.exercises.map { it.copy(supersetGroupId = "ss-1") }) else tpl
            }
        )
        var opened = false
        assertThrows(IllegalArgumentException::class.java) {
            LocalDataArchiveCodec.write(
                LocalDataArchive(LocalDataArchiveFixtures.metadata(archiveVersion = 13), withSuperset)
            ) {
                opened = true
                ByteArrayOutputStream()
            }
        }
        assertThat(opened).isFalse()

        val v14Json = ByteArrayOutputStream().also { out ->
            LocalDataArchiveCodec.write(
                LocalDataArchive(LocalDataArchiveFixtures.metadata(archiveVersion = 14), withSuperset)
            ) { out }
        }.toString(Charsets.UTF_8.name())
        val downgraded = v14Json.replace("\"archiveVersion\":14", "\"archiveVersion\":13")
        val error = assertThrows(LocalDataArchiveException::class.java) {
            LocalDataArchiveCodec.read(downgraded.byteInputStream())
        }
        assertThat(error.rejection).isEqualTo(ArchiveRejection.MALFORMED)
    }
}
