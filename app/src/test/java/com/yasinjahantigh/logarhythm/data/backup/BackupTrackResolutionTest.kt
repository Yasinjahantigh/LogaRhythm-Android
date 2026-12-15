package com.yasinjahantigh.logarhythm.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupTrackResolutionTest {

    @Test
    fun reusedTrackIdWithDifferentMetadataDoesNotAttachBackupDataToWrongTrack() {
        val backupMetadataKey = "original title|original artist|100"
        val currentTrackMetadata = mapOf("local:42" to "different title|different artist|100")

        assertNull(
            resolveBackupTrackId(
                backupId = "local:42",
                backupMetadataKey = backupMetadataKey,
                idToMetadataKey = currentTrackMetadata,
                metadataKeyToId = emptyMap()
            )
        )
    }

    @Test
    fun matchingMetadataCanResolveTrackByIdOrMetadata() {
        val backupMetadataKey = "original title|original artist|100"
        val currentTrackMetadata = mapOf("local:42" to backupMetadataKey)

        assertEquals(
            "local:42",
            resolveBackupTrackId(
                backupId = "local:42",
                backupMetadataKey = backupMetadataKey,
                idToMetadataKey = currentTrackMetadata,
                metadataKeyToId = emptyMap()
            )
        )
        assertEquals(
            "local:77",
            resolveBackupTrackId(
                backupId = "local:42",
                backupMetadataKey = backupMetadataKey,
                idToMetadataKey = currentTrackMetadata,
                metadataKeyToId = mapOf(backupMetadataKey to "local:77")
            )
        )
    }
}
