package com.yasinjahantigh.logarhythm.data.room

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SyncProtocolStateDaoTest {

    @Test
    fun cursorsEntityMappingsAndPendingAcksPersist() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, MusicDatabase::class.java)
            .addMigrations(*MusicDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = database.syncProtocolStateDao()
            val cursor = SyncCursorEntity("room-1", "android-1", 42L, ackPending = true)
            val mapping = SyncEntityMappingEntity(
                roomId = "room-1",
                entityType = "track",
                entityId = "entity-1",
                localEntityId = "local-1",
                revision = 3L,
                cursor = 42L
            )
            val ack = SyncPendingCommandAckEntity(
                roomId = "room-1",
                commandId = "command-1",
                targetDeviceId = "android-1",
                outcome = "accepted",
                detail = null
            )
            val tombstone = SyncAppliedTombstoneEntity(
                roomId = "room-1",
                entityType = "track",
                entityId = "entity-deleted",
                localEntityId = "local-deleted",
                tombstoneId = "tombstone-1",
                cursor = 43L
            )

            dao.saveCursor(cursor)
            dao.saveMapping(mapping)
            dao.savePendingAck(ack)
            dao.saveTombstone(tombstone)

            assertEquals(cursor, dao.getCursor("room-1", "android-1"))
            assertEquals(mapping, dao.getMapping("room-1", "track", "entity-1"))
            assertEquals(ack, dao.getPendingAcks("room-1").single())
            assertEquals(tombstone, dao.getTombstone("room-1", "track", "entity-deleted"))

            dao.deletePendingAck("room-1", "command-1")
            assertEquals(emptyList<SyncPendingCommandAckEntity>(), dao.getPendingAcks("room-1"))
            assertNotNull(dao.getMappingForLocalId("room-1", "track", "local-1"))
        } finally {
            database.close()
        }
    }
}
