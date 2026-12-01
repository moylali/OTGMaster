package app.fayaz.containermaster

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * The UI's view of the engine ([EngineProvider]), from the ":ui" process. Every call is a
 * synchronous IPC, so call it off the main thread. Nothing here holds an engine object: the UI
 * gets copies (ids, names, formats, log lines) and sends commands.
 */
class EngineClient(context: Context) {
    private val resolver = context.applicationContext.contentResolver
    private val uri = Uri.parse("content://${EngineProvider.AUTHORITY}")

    data class OpenContainer(val id: String, val name: String, val format: String, val fileSystem: String, val readOnly: Boolean = true)
    data class State(val open: List<OpenContainer>, val logs: List<String>, val idleMinutes: Int)
    sealed class OpenResult {
        /** Opened; [id] is the container's, the hidden volume's when that is what opened. */
        data class Ok(val id: String?) : OpenResult(); object WrongPassword : OpenResult(); object AlreadyOpen : OpenResult()
        data class Failed(val message: String) : OpenResult()
    }

    private fun call(method: String, arg: String? = null, extras: Bundle? = null): Bundle =
        resolver.call(uri, method, arg, extras) ?: Bundle()

    fun state(): State {
        val b = call(EngineProvider.M_STATE)
        @Suppress("DEPRECATION")
        val open = b.getParcelableArrayList<Bundle>(EngineProvider.K_OPEN).orEmpty().map {
            OpenContainer(it.getString("id")!!, it.getString("name")!!, it.getString("format")!!, it.getString("fs")!!, it.getBoolean("ro", true))
        }
        return State(open, b.getStringArrayList(EngineProvider.K_LOGS).orEmpty(), b.getInt(EngineProvider.K_IDLE, 15))
    }

    /** Emits once at once, then whenever the engine's state changes. */
    fun states(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { trySend(Unit) }
        }
        resolver.registerContentObserver(EngineProvider.STATE_URI, false, observer)
        trySend(Unit)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }

    /** A picked file's format and, for one with a password, the ID its saved password is under. */
    data class Detected(val format: ContainerFormat, val passwordId: String?, val problem: String? = null, val hiddenPasswordId: String? = null)

    /** A file's or a picked folder's format; for a folder that is no repository, [Detected.problem] says why. */
    fun detect(uri: Uri, name: String): Detected {
        val b = call(EngineProvider.M_DETECT, uri.toString(), Bundle().apply { putString(EngineProvider.K_NAME, name) })
        return Detected(ContainerFormat.valueOf(b.getString(EngineProvider.K_FORMAT) ?: "VERACRYPT"), b.getString(EngineProvider.K_ID),
            b.getString(EngineProvider.K_MESSAGE).takeIf { b.getString(EngineProvider.K_FORMAT) == null },
            b.getString(EngineProvider.K_HIDDEN_ID))
    }

    /**
     * VeraCrypt's options beyond the password and PIM, as OTG Master's form has them. Cipher and
     * hash are VeraCryptCipher and VeraCryptHash names. [hiddenPassword], when set, protects the
     * hidden volume while the outer one is open for writing; open() clears it.
     */
    data class VeraCryptForm(
        val cipher: String = "AES", val hash: String = "SHA512", val keyfiles: List<Uri> = emptyList(),
        val backupHeader: Boolean = false,
        val hiddenPassword: CharArray? = null, val hiddenPim: Int? = null, val hiddenKeyfiles: List<Uri> = emptyList(),
        val hiddenCipher: String = "AES", val hiddenHash: String = "SHA512",
    )

    /** Opens [uri] as [format], for writing if [writable] (VeraCrypt and LUKS); [password] is cleared here once sent, and by the engine after use. */
    fun open(format: ContainerFormat, uri: Uri, name: String, password: CharArray = CharArray(0), pim: Int? = null,
             writable: Boolean = false, veraCrypt: VeraCryptForm? = null): OpenResult {
        val extras = Bundle().apply {
            putString(EngineProvider.K_FORMAT, format.name); putString(EngineProvider.K_NAME, name)
            putBoolean(EngineProvider.K_WRITABLE, writable)
            putCharArray(EngineProvider.K_PASSWORD, password); pim?.let { putInt(EngineProvider.K_PIM, it) }
            veraCrypt?.let { v ->
                putString(EngineProvider.K_CIPHER, v.cipher); putString(EngineProvider.K_HASH, v.hash)
                putStringArrayList(EngineProvider.K_KEYFILES, ArrayList(v.keyfiles.map { it.toString() }))
                putBoolean(EngineProvider.K_BACKUP_HEADER, v.backupHeader)
                v.hiddenPassword?.let { hp ->
                    putCharArray(EngineProvider.K_HIDDEN_PASSWORD, hp); v.hiddenPim?.let { putInt(EngineProvider.K_HIDDEN_PIM, it) }
                    putStringArrayList(EngineProvider.K_HIDDEN_KEYFILES, ArrayList(v.hiddenKeyfiles.map { it.toString() }))
                    putString(EngineProvider.K_HIDDEN_CIPHER, v.hiddenCipher); putString(EngineProvider.K_HIDDEN_HASH, v.hiddenHash)
                }
            }
        }
        try {
            val b = call(EngineProvider.M_OPEN, uri.toString(), extras)
            return when (b.getString(EngineProvider.K_RESULT)) {
                EngineProvider.R_OK -> OpenResult.Ok(b.getString(EngineProvider.K_ID))
                EngineProvider.R_WRONG -> OpenResult.WrongPassword
                EngineProvider.R_ALREADY -> OpenResult.AlreadyOpen
                else -> OpenResult.Failed(b.getString(EngineProvider.K_MESSAGE) ?: "unknown error")
            }
        } finally {
            password.fill('\u0000'); extras.getCharArray(EngineProvider.K_PASSWORD)?.fill('\u0000')
            veraCrypt?.hiddenPassword?.fill('\u0000'); extras.getCharArray(EngineProvider.K_HIDDEN_PASSWORD)?.fill('\u0000')
        }
    }

    /** One volume of a disk image: what is in it, or why it cannot be opened ([problem]). */
    data class Slice(val number: Int, val name: String, val bytes: Long, val fileSystem: String?, val problem: String?)

    /** The volumes of the disk image [uri]; or the reason it could not be read. */
    fun slices(uri: Uri, name: String): Pair<List<Slice>, String?> {
        val b = call(EngineProvider.M_SLICES, uri.toString(), Bundle().apply { putString(EngineProvider.K_NAME, name) })
        @Suppress("DEPRECATION")
        val list = b.getParcelableArrayList<Bundle>(EngineProvider.K_SLICES).orEmpty().map {
            Slice(it.getInt("number"), it.getString("name") ?: "", it.getLong("bytes"), it.getString("fs"), it.getString("problem"))
        }
        return list to b.getString(EngineProvider.K_MESSAGE)
    }

    /** Opens volume [number] of the disk image [uri], read-only. */
    fun openSlice(uri: Uri, name: String, number: Int): OpenResult {
        val b = call(EngineProvider.M_OPEN, uri.toString(), Bundle().apply {
            putString(EngineProvider.K_FORMAT, ContainerFormat.IMAGE.name); putString(EngineProvider.K_NAME, name)
            putInt(EngineProvider.K_SLICE, number)
        })
        return when (b.getString(EngineProvider.K_RESULT)) {
            EngineProvider.R_OK -> OpenResult.Ok(b.getString(EngineProvider.K_ID))
            EngineProvider.R_ALREADY -> OpenResult.AlreadyOpen
            EngineProvider.R_WRONG -> OpenResult.WrongPassword
            else -> OpenResult.Failed(b.getString(EngineProvider.K_MESSAGE) ?: "unknown error")
        }
    }

    fun lock(id: String) { call(EngineProvider.M_LOCK, id) }
    fun lockAll() { call(EngineProvider.M_LOCK_ALL) }
    fun setIdle(minutes: Int) { call(EngineProvider.M_SET_IDLE, extras = Bundle().apply { putInt(EngineProvider.K_IDLE, minutes) }) }
    fun clearLogs() { call(EngineProvider.M_CLEAR_LOGS) }
}
