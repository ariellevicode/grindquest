package app.grindquest.desktop

import java.io.File
import java.io.RandomAccessFile
import java.nio.channels.FileLock
import java.util.UUID

/** The folder this PC keeps its data in, held by one running copy of the app at a time. */
class Home private constructor(val folder: File, @Suppress("unused") private val lock: FileLock) {
    private val knock = File(folder, KNOCK)

    val journal = File(folder, "journal.jsonl")

    val device: String by lazy {
        val file = File(folder, "device")
        if (!file.exists()) file.writeText(UUID.randomUUID().toString().take(8))
        file.readText().trim()
    }

    /** True once after someone started the app a second time, which means: show yourself. */
    fun knocked(): Boolean = knock.exists() && knock.delete()

    companion object {
        private const val KNOCK = "open"

        val default: File
            get() = System.getenv("GRINDQUEST_HOME")?.let(::File)
                ?: System.getenv("APPDATA")?.let { File(it, "grindquest") }
                ?: File(System.getProperty("user.home"), ".grindquest")

        /** Null when another copy already runs. That copy is asked to open its window. */
        fun take(folder: File = default): Home? {
            folder.mkdirs()
            val lock = runCatching { RandomAccessFile(File(folder, "lock"), "rw").channel.tryLock() }.getOrNull()
            if (lock == null) {
                File(folder, KNOCK).writeText("")
                return null
            }
            File(folder, KNOCK).delete()
            return Home(folder, lock)
        }
    }
}
