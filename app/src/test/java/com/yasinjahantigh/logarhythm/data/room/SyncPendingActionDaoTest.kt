package com.yasinjahantigh.logarhythm.data.room

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SyncPendingActionDaoTest {

    @Test
    fun pendingRemoteActionSurvivesDaoReadAndCanBeRemoved() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, MusicDatabase::class.java)
            .addMigrations(*MusicDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = database.syncPendingActionDao()
            val action = SyncPendingActionEntity(
                commandId = "command-1",
                action = "play_track",
                title = "Song",
                artist = "Artist",
                album = "Album",
                durationMs = 180_000L,
                positionMs = 12_000L,
                createdAtMs = 100L
            )

            dao.upsert(action)
            assertEquals(listOf(action), dao.getPending())

            dao.delete(action.commandId)
            assertEquals(emptyList<SyncPendingActionEntity>(), dao.getPending())
        } finally {
            database.close()
        }
    }
}
