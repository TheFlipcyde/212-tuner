package com.ryanbond.tuner212.feedback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CrashStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun savesAndClearsLastCrash() {
        val store = CrashStore(folder.newFile("last_crash.txt").also { it.delete() })
        assertFalse(store.hasCrash())
        store.save(Thread.currentThread(), IllegalStateException("rpm lock failed"))
        assertTrue(store.hasCrash())
        val text = store.read().orEmpty()
        assertTrue(text.contains("IllegalStateException"))
        assertTrue(text.contains("rpm lock failed"))
        store.clear()
        assertFalse(store.hasCrash())
    }

    @Test
    fun promptsOnceUntilANewCrash() {
        val crash = folder.newFile("last_crash.txt").also { it.delete() }
        val prompted = folder.newFile("last_crash_prompted.txt").also { it.delete() }
        val store = CrashStore(crash, prompted)
        store.save(Thread.currentThread(), RuntimeException("first"))
        assertTrue(store.shouldPrompt())
        store.markPrompted()
        assertFalse(store.shouldPrompt())
        assertTrue(store.hasCrash())
        store.save(Thread.currentThread(), RuntimeException("second"))
        assertTrue(store.shouldPrompt())
    }
}
