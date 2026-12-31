package com.ryanbond.tuner212.feedback

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

class CrashStore(
    private val file: File,
    private val promptedFile: File = File(file.parentFile, PROMPTED_NAME),
) {
    constructor(context: Context) : this(File(context.filesDir, FILE_NAME))

    fun save(thread: Thread, error: Throwable) {
        val writer = StringWriter()
        error.printStackTrace(PrintWriter(writer))
        file.writeText(
            buildString {
                appendLine("thread=${thread.name}")
                appendLine("time=${System.currentTimeMillis()}")
                appendLine(writer.toString())
            },
        )
        if (promptedFile.exists()) promptedFile.delete()
    }

    fun read(): String? = if (file.exists()) file.readText() else null

    fun hasCrash(): Boolean = file.exists() && file.length() > 0L

    fun shouldPrompt(): Boolean = hasCrash() && !promptedFile.exists()

    fun markPrompted() {
        promptedFile.writeText("1")
    }

    fun clear() {
        if (file.exists()) file.delete()
        if (promptedFile.exists()) promptedFile.delete()
    }

    companion object {
        const val FILE_NAME = "last_crash.txt"
        const val PROMPTED_NAME = "last_crash_prompted.txt"
    }
}
