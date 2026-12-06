package com.picklecallback.pipeline.call

import com.picklecallback.pipeline.call.CallStateTracker.Companion.STATE_IDLE
import com.picklecallback.pipeline.call.CallStateTracker.Companion.STATE_OFFHOOK
import com.picklecallback.pipeline.call.CallStateTracker.Companion.STATE_RINGING
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CallStateTrackerTest {

    private lateinit var tracker: CallStateTracker

    @Before
    fun setUp() {
        tracker = CallStateTracker()
    }

    @Test
    fun `ringing to idle without offhook detects missed or rejected call`() {
        assertFalse(tracker.onPhoneStateChanged(STATE_RINGING))
        assertTrue(tracker.onPhoneStateChanged(STATE_IDLE))
    }

    @Test
    fun `ringing to offhook to idle does not detect missed call`() {
        assertFalse(tracker.onPhoneStateChanged(STATE_RINGING))
        assertFalse(tracker.onPhoneStateChanged(STATE_OFFHOOK))
        assertFalse(tracker.onPhoneStateChanged(STATE_IDLE))
    }

    @Test
    fun `outgoing call offhook to idle does not detect missed call`() {
        assertFalse(tracker.onPhoneStateChanged(STATE_OFFHOOK))
        assertFalse(tracker.onPhoneStateChanged(STATE_IDLE))
    }

    @Test
    fun `standalone idle does not detect missed call`() {
        assertFalse(tracker.onPhoneStateChanged(STATE_IDLE))
    }

    @Test
    fun `duplicate ringing broadcasts followed by idle trigger once`() {
        assertFalse(tracker.onPhoneStateChanged(STATE_RINGING))
        assertFalse(tracker.onPhoneStateChanged(STATE_RINGING))
        assertTrue(tracker.onPhoneStateChanged(STATE_IDLE))
    }

    @Test
    fun `duplicate idle broadcasts after ringing trigger only on first idle`() {
        assertFalse(tracker.onPhoneStateChanged(STATE_RINGING))
        assertTrue(tracker.onPhoneStateChanged(STATE_IDLE))
        assertFalse(tracker.onPhoneStateChanged(STATE_IDLE))
    }

    @Test
    fun `consecutive missed calls each trigger once`() {
        assertFalse(tracker.onPhoneStateChanged(STATE_RINGING))
        assertTrue(tracker.onPhoneStateChanged(STATE_IDLE))

        assertFalse(tracker.onPhoneStateChanged(STATE_RINGING))
        assertTrue(tracker.onPhoneStateChanged(STATE_IDLE))
    }

    @Test
    fun `missed call after answered call triggers accurately`() {
        // First call: answered
        assertFalse(tracker.onPhoneStateChanged(STATE_RINGING))
        assertFalse(tracker.onPhoneStateChanged(STATE_OFFHOOK))
        assertFalse(tracker.onPhoneStateChanged(STATE_IDLE))

        // Second call: missed
        assertFalse(tracker.onPhoneStateChanged(STATE_RINGING))
        assertTrue(tracker.onPhoneStateChanged(STATE_IDLE))
    }

    @Test
    fun `call waiting ringing while offhook does not falsely trigger on idle`() {
        assertFalse(tracker.onPhoneStateChanged(STATE_RINGING))
        assertFalse(tracker.onPhoneStateChanged(STATE_OFFHOOK))
        assertFalse(tracker.onPhoneStateChanged(STATE_RINGING))
        assertFalse(tracker.onPhoneStateChanged(STATE_IDLE))
    }

    @Test
    fun `null and unknown states are ignored without breaking ringing transition`() {
        assertFalse(tracker.onPhoneStateChanged(null))
        assertFalse(tracker.onPhoneStateChanged("UNKNOWN"))
        assertFalse(tracker.onPhoneStateChanged(STATE_RINGING))
        assertFalse(tracker.onPhoneStateChanged(null))
        assertFalse(tracker.onPhoneStateChanged("OTHER"))
        assertTrue(tracker.onPhoneStateChanged(STATE_IDLE))
    }

    @Test
    fun `reset clears pending ringing state`() {
        assertFalse(tracker.onPhoneStateChanged(STATE_RINGING))
        tracker.reset()
        assertFalse(tracker.onPhoneStateChanged(STATE_IDLE))
    }
}
