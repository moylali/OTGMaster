package app.fayaz.otgmaster

import android.content.Context
import java.io.File

/**
 * A crash, kept for the next start, so the next Report issue says what it was.
 *
 * The log lives in memory, so a crash took it along: #200's reporter saw the app crash
 * twice and could not send a log of either. The handler writes one line per crash (the
 * time, the process, the exception types and the top stack frames) and the engine logs it
 * when it next starts. Exception messages are left out: they can carry file and folder
 * names, which reports mask everywhere else.
 */
object CrashRecord {
    private const val FILE = "last_crash.txt"
    private const val MAX_FRAMES = 8
    private const val MAX_LINES = 5

    fun install(context: Context, process: String) {
        val file = File(context.noBackupFilesDir, FILE)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            runCatching { file.appendText(describe(e, process) + "\n") }
            previous?.uncaughtException(thread, e)
        }
    }

    /** Logs and forgets what [install] kept. Called once, in the engine's process. */
    fun takeAndLog(context: Context, log: (String) -> Unit) {
        val file = File(context.noBackupFilesDir, FILE)
        val lines = runCatching { file.readLines() }.getOrDefault(emptyList()).filter { it.isNotBlank() }
        lines.takeLast(MAX_LINES).forEach { log("The app closed unexpectedly $it") }
        if (lines.isNotEmpty()) file.delete()
    }

    internal fun describe(e: Throwable, process: String, now: Long = System.currentTimeMillis()): String {
        val time = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date(now))
        val chain = generateSequence(e) { it.cause }.take(3).joinToString("; caused by ") { t ->
            t.javaClass.name + " at " + t.stackTrace.take(MAX_FRAMES).joinToString(" < ") {
                "${it.className}.${it.methodName}:${it.lineNumber}"
            }
        }
        return "on $time in the $process process: $chain"
    }
}
