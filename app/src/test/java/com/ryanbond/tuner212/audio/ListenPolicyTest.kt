package com.ryanbond.tuner212.audio

import com.ryanbond.tuner212.data.AppTab
import org.junit.Assert.assertFalse
import org.junit.Test

class ListenPolicyTest {
    @Test
    fun openingCamDoesNotStartListening() {
        assertFalse(ListenPolicy.tabChangeStartsListening(AppTab.CAMERA))
        assertFalse(ListenPolicy.tabChangeStartsListening(AppTab.LIVE))
        assertFalse(ListenPolicy.tabChangeStartsListening(AppTab.TUNE))
    }
}
