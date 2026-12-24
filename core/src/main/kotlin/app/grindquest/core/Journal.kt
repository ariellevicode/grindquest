package app.grindquest.core

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Where records are kept. Tests use a list; the apps use [FileJournal]. */
interface Journal {
    fun read(): List<Record>
    fun append(records: List<Record>)
    fun rewrite(records: Collection<Record>)
}

/**
 * One JSON record per line. Logging only ever adds a line, so it is quick and a crash can damage
 * nothing but the last line, which is skipped when reading.
 */
class FileJournal(private val file: File) : Journal {
    override fun read(): List<Record> {
        if (!file.exists()) return emptyList()
        val lines = file.readLines()
        if (lines.isNotEmpty() && !endsWithNewline()) file.appendText("\n")
        return lines.mapNotNull { line ->
            if (line.isBlank()) null
            else runCatching { GrindJson.decodeFromString(Record.serializer(), line) }.getOrNull()
        }
    }

    override fun append(records: List<Record>) {
        if (records.isEmpty()) return
        file.absoluteFile.parentFile?.mkdirs()
        FileOutputStream(file, true).use { out ->
            out.write(encode(records).toByteArray())
            out.fd.sync()
        }
    }

    override fun rewrite(records: Collection<Record>) {
        file.absoluteFile.parentFile?.mkdirs()
        val next = File(file.path + ".new")
        FileOutputStream(next).use { out ->
            out.write(encode(records).toByteArray())
            out.fd.sync()
        }
        Files.move(next.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    private fun endsWithNewline(): Boolean =
        file.length() == 0L || java.io.RandomAccessFile(file, "r").use {
            it.seek(it.length() - 1)
            it.read() == '\n'.code
        }

    private fun encode(records: Collection<Record>) = buildString {
        for (record in records) append(GrindJson.encodeToString(Record.serializer(), record)).append('\n')
    }
}

class MemoryJournal(private val lines: MutableList<Record> = mutableListOf()) : Journal {
    override fun read() = lines.toList()
    override fun append(records: List<Record>) { lines += records }
    override fun rewrite(records: Collection<Record>) { val copy = records.toList(); lines.clear(); lines += copy }
}

/** The records in memory, backed by a journal. Not thread-safe; [Quest] does the locking. */
class RecordStore(private val journal: Journal) {
    private val records = LinkedHashMap<String, Record>()

    init {
        val lines = journal.read()
        for (record in lines) if (record.beats(records[record.key])) records[record.key] = record
        if (lines.size > records.size * 2 + 200) journal.rewrite(records.values)
    }

    val all: Collection<Record> get() = records.values
    operator fun get(key: String): Record? = records[key]

    /** Keeps the records that are newer than what is already here, and returns those. */
    fun merge(incoming: List<Record>): List<Record> {
        val accepted = ArrayList<Record>()
        for (record in incoming) {
            if (record.beats(records[record.key])) {
                records[record.key] = record
                accepted += record
            }
        }
        journal.append(accepted)
        return accepted
    }
}
