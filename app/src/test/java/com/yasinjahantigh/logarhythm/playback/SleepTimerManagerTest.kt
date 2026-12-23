package com.yasinjahantigh.logarhythm.playback

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.yasinjahantigh.logarhythm.data.datastore.PreferencesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SleepTimerManagerTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createManager(): SleepTimerManager {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = kotlinx.coroutines.CoroutineScope(testDispatcher + kotlinx.coroutines.SupervisorJob())
        ) {
            File(ctx.cacheDir, "sleep_timer_test_${System.nanoTime()}.preferences_pb")
        }
        return SleepTimerManager(ctx, PreferencesManager(dataStore, ctx))
    }

    @Test
    fun sleepTimer_startsAndCancelsCleanly() = runTest {
        val manager = createManager()
        assertNull(manager.remainingMs.value)
        assertFalse(manager.isEndOfTrack.value)

        manager.startTimer(15)
        assertNotNull(manager.remainingMs.value)
        assertTrue(manager.remainingMs.value!! > 0L)
        assertFalse(manager.isEndOfTrack.value)

        manager.extendByMinutes(10)
        assertTrue((manager.remainingMs.value ?: 0L) > 20 * 60 * 1000L)

        manager.cancelTimer()
        assertNull(manager.remainingMs.value)
        assertFalse(manager.isEndOfTrack.value)
    }

    @Test
    fun sleepTimer_startEndOfTrackSetsFlag() = runTest {
        val manager = createManager()
        manager.startEndOfTrack()

        assertTrue(manager.isEndOfTrack.value)
        assertEquals(0L, manager.remainingMs.value)

        manager.cancelTimer()
        assertFalse(manager.isEndOfTrack.value)
        assertNull(manager.remainingMs.value)
    }

    @Test
    fun sleepTimer_startTimerTracksSetsRemainingTracks() = runTest {
        val manager = createManager()
        assertNull(manager.remainingTracks.value)

        manager.startTimerTracks(5)
        assertEquals(5, manager.remainingTracks.value)
        assertFalse(manager.isEndOfTrack.value)

        manager.startTimerTracks(1)
        assertEquals(1, manager.remainingTracks.value)
        assertTrue(manager.isEndOfTrack.value)

        manager.cancelTimer()
        assertNull(manager.remainingTracks.value)
        assertFalse(manager.isEndOfTrack.value)
    }
}
