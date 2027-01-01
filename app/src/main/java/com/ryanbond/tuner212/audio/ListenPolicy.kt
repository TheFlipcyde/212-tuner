package com.ryanbond.tuner212.audio

import com.ryanbond.tuner212.data.AppTab

/**
 * Tab changes never start the microphone.
 * Listen, or a guided step the user started, keeps running across tabs.
 * Live and Cam keep showing STOP while that session is running.
 */
object ListenPolicy {
    fun tabChangeStartsListening(tab: AppTab): Boolean {
        return false
    }
}
