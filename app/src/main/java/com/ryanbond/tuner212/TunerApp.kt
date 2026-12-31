package com.ryanbond.tuner212

import android.app.Application
import com.ryanbond.tuner212.feedback.AppLog
import com.ryanbond.tuner212.feedback.CrashStore
import com.ryanbond.tuner212.training.TrainingService
import java.io.File

class TunerApp : Application() {
    lateinit var crashStore: CrashStore
        private set
    lateinit var log: AppLog
        private set
    lateinit var training: TrainingService
        private set

    override fun onCreate() {
        super.onCreate()
        crashStore = CrashStore(this)
        log = AppLog(persistFile = File(filesDir, "app_log.txt"))
        training = TrainingService(this)
        training.schedule()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                crashStore.save(thread, error)
                log.add("Crash on ${thread.name}: ${error.javaClass.simpleName}: ${error.message}")
            } catch (_: Exception) {
            }
            previous?.uncaughtException(thread, error)
        }
        log.add("App start ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
    }
}
