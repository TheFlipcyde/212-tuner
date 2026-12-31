package com.ryanbond.tuner212.training

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.ryanbond.tuner212.TunerApp

class TrainingUploadWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as TunerApp
        val pass = app.training.uploadDue()
        return if (pass.retry) Result.retry() else Result.success()
    }
}
