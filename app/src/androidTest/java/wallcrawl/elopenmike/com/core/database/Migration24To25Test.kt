package wallcrawl.elopenmike.com.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import wallcrawl.elopenmike.com.core.database.entity.HealthConnectExportEntity

@RunWith(AndroidJUnit4::class)
class Migration24To25Test {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var database: WallCrawlDatabase? = null

    @After
    fun tearDown() {
        database?.close()
        context.deleteDatabase(DATABASE_NAME)
    }

    @Test
    fun migratesToSchema25WithHealthConnectExportsTableForeignKeyAndDeleteAllCleanup() = runBlocking<Unit> {
        context.deleteDatabase(DATABASE_NAME)
        context.openOrCreateDatabase(DATABASE_NAME, Context.MODE_PRIVATE, null).use { db ->
            LegacyDatabaseFixtures.createSchema(db, version = 11)
            LegacyDatabaseFixtures.insertProfile(db, version = 11, onboarded = true)
            LegacyDatabaseFixtures.insertHistoryAndTemplate(db)
            db.version = 11
        }

        val db = Room.databaseBuilder(context, WallCrawlDatabase::class.java, DATABASE_NAME)
            .addMigrations(*WallCrawlDatabase.ALL_MIGRATIONS)
            .build()
            .also { database = it }

        val sqlite = db.openHelper.writableDatabase
        assertThat(sqlite.version).isEqualTo(WALLCRAWL_SCHEMA_VERSION)

        val exportDao = db.healthConnectExportDao()
        assertThat(exportDao.getAll()).isEmpty()

        exportDao.upsert(
            HealthConnectExportEntity(
                sessionId = "session-7",
                clientRecordId = "wallcrawl-session-session-7",
                clientRecordVersion = 1L,
                healthConnectRecordId = "hc-rec-7",
                status = "EXPORTED",
                lastAttemptAtTimestamp = 1_700_000_000_000L,
                lastExportedAtTimestamp = 1_700_000_000_000L,
                lastErrorCode = null
            )
        )
        assertThat(exportDao.countTrackedExternalRecords()).isEqualTo(1)
        sqlite.query("PRAGMA foreign_key_check").use { cursor ->
            assertThat(cursor.count).isEqualTo(0)
        }

        // Delete all local data must remove health_connect_exports rows too.
        db.localDataBackupDao().deleteAll()
        assertThat(exportDao.getAll()).isEmpty()
        assertThat(exportDao.countTrackedExternalRecords()).isEqualTo(0)
    }

    private companion object {
        const val DATABASE_NAME = "migration-24-25.db"
    }
}
