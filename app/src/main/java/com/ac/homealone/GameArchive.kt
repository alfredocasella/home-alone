package com.ac.homealone

import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** Converts an untrusted ZIP to a private, bounded DOSBox Pure boot archive. */
internal object GameArchive {
    private const val MAX_ZIP = 64L * 1024 * 1024
    private const val MAX_ENTRY = 64L * 1024 * 1024
    private const val MAX_TOTAL = 128L * 1024 * 1024
    private const val MAX_ENTRIES = 2048
    private val component = Regex("[A-Za-z0-9_~!#&()+, .-]{1,63}")
    private val bootName = Regex("[A-Z0-9_~-]{1,8}\\.(EXE|COM|BAT)")
    private val bootDirectory = Regex("[A-Z0-9_~-]{1,8}(\\.[A-Z0-9_~-]{1,3})?")
    private val diskExtensions = setOf("ZIP", "DOSZ", "IMG", "ISO", "CUE", "CHD")
    private val reserved = setOf("DOSBOX.BAT", "DOSBOX.CONF", "AUTOBOOT.DBP")

    class Invalid(message: String) : IOException(message)

    fun stage(input: InputStream, file: File) {
        file.outputStream().use { transfer(input, it, MAX_ZIP) }
    }

    fun executables(file: File): List<String> = ZipFile(file).use { zip ->
        val (contents, skipped) = entries(zip).partition { (entry, name) ->
            entry.isDirectory || !isAccessory(name)
        }
        val wrapper = sharedWrapper(contents)
        val candidates = contents.filter { (entry, name) ->
            !entry.isDirectory && isStartupPath(name.removePrefix(wrapper)) && validExecutable(zip, entry, name)
        }.map { it.second }.sorted()
        if (candidates.isEmpty()) {
            val detail = if (skipped.isEmpty()) "" else {
                val examples = skipped.take(3).joinToString(", ") { it.second }
                val more = if (skipped.size > 3) ", …" else ""
                " Unused configuration, archive or disk image files: $examples$more."
            }
            throw Invalid("No valid DOS startup file found. Use a DOS EXE, COM or BAT file with an 8.3 name in a DOS-compatible path.$detail")
        }
        candidates
    }

    fun install(
        input: File, startup: String, destination: File,
        exitOnReturn: Boolean = false, useAdLib: Boolean = false,
    ) {
        val temp = File.createTempFile("dos-install-", ".tmp", destination.parentFile)
        try {
            ZipFile(input).use { zip ->
                val contents = entries(zip).filter { (entry, name) -> !entry.isDirectory && !isAccessory(name) }
                val wrapper = sharedWrapper(contents)
                val relativeStartup = startup.removePrefix(wrapper)
                val boot = contents.find { (entry, name) -> !entry.isDirectory && name == startup }
                if (!isStartupPath(relativeStartup) || boot == null || !validExecutable(zip, boot.first, startup))
                    throw Invalid("The selected startup file is missing or invalid.")
                val configPath = relativeStartup.substringBeforeLast('/', "").let {
                    if (it.isEmpty()) "HA.CFG" else "$it/HA.CFG"
                }
                ZipOutputStream(temp.outputStream().buffered()).use { output ->
                    var remaining = MAX_TOTAL
                    for ((entry, name) in contents) {
                        val path = name.removePrefix(wrapper)
                        output.putNextEntry(ZipEntry(path).apply { time = 315532800000L })
                        val crc = CRC32()
                        val size = zip.getInputStream(entry).use {
                            if (useAdLib && path == configPath && entry.size == 4L) {
                                val config = ByteArray(4)
                                DataInputStream(it).readFully(config)
                                if (it.read() != -1) throw Invalid("Damaged ZIP entry: $name")
                                crc.update(config)
                                // HACONFIG uses 8 for Roland MT-32 and 4 for AdLib.
                                if (config[1] == 8.toByte()) config[1] = 4
                                output.write(config)
                                4L
                            } else {
                                transfer(it, output, minOf(MAX_ENTRY, remaining), crc)
                            }
                        }
                        if (size != entry.size || crc.value != entry.crc)
                            throw Invalid("Damaged ZIP entry: $name")
                        remaining -= size
                        output.closeEntry()
                    }
                    output.putNextEntry(ZipEntry("DOSBOX.BAT").apply { time = 315532800000L })
                    val executable = relativeStartup.substringAfterLast('/')
                    val directory = relativeStartup.substringBeforeLast('/', "")
                    val command = if (executable.endsWith(".BAT")) "CALL $executable" else executable
                    val script = buildString {
                        append("@ECHO OFF\r\n")
                        if (directory.isNotEmpty()) {
                            append("CD \\").append(directory.replace('/', '\\')).append("\r\n")
                        }
                        append(command).append("\r\n")
                        if (exitOnReturn) append("EXIT\r\n")
                    }
                    output.write(script.toByteArray(Charsets.US_ASCII))
                    output.closeEntry()
                }
            }
            if (!temp.renameTo(destination)) throw IOException("Could not save the game archive.")
        } finally {
            temp.delete()
        }
    }

    private fun entries(zip: ZipFile): List<Pair<ZipEntry, String>> {
        if (zip.size() > MAX_ENTRIES) throw Invalid("The ZIP has too many files.")
        var remaining = MAX_TOTAL
        val files = mutableMapOf<String, Boolean>()
        val entries = zip.entries().asSequence().map { entry ->
            val path = entry.name.removeSuffix("/")
            val segments = path.split('/')
            if (path.length > 200 || segments.size > 12 || segments.any {
                    !component.matches(it) || it == "." || it == ".." ||
                        it.startsWith(' ') || it.endsWith(' ') || it.endsWith('.')
                }) throw Invalid("The ZIP contains an unsafe or unsupported file path.")
            val name = path.uppercase(Locale.ROOT)
            if (files.put(name, entry.isDirectory) != null)
                throw Invalid("The ZIP contains duplicate DOS paths.")
            if (entry.size !in 0..minOf(MAX_ENTRY, remaining) || (entry.isDirectory && entry.size != 0L))
                throw Invalid("The ZIP exceeds the allowed unpacked size.")
            remaining -= entry.size
            entry to name
        }.toList()
        for ((_, name) in entries) {
            var parent = name.substringBeforeLast('/', "")
            while (parent.isNotEmpty()) {
                if (files[parent] == false) throw Invalid("A ZIP path is both a file and a directory.")
                parent = parent.substringBeforeLast('/', "")
            }
        }
        return entries
    }

    private fun isAccessory(path: String): Boolean {
        val name = path.substringAfterLast('/')
        return name in reserved || name.substringAfterLast('.', "") in diskExtensions
    }

    // A ZIP made from a single outer folder often has a host filename that DOS cannot address.
    private fun sharedWrapper(contents: List<Pair<ZipEntry, String>>): String {
        val files = contents.filterNot { it.first.isDirectory }.map { it.second }
        var parent = files.firstOrNull()?.substringBeforeLast('/', "").orEmpty()
        while (parent.isNotEmpty() && files.any { !it.startsWith("$parent/") }) {
            parent = parent.substringBeforeLast('/', "")
        }
        // Keep ordinary DOS directories in place, including the program's working directory.
        return if (parent.split('/').any { it.isNotEmpty() && !bootDirectory.matches(it) }) "$parent/" else ""
    }

    private fun isStartupPath(path: String): Boolean {
        val parts = path.split('/')
        return bootName.matches(parts.last()) && parts.dropLast(1).all(bootDirectory::matches) &&
            path.length <= 79
    }

    private fun validExecutable(zip: ZipFile, entry: ZipEntry, name: String): Boolean =
        zip.getInputStream(entry).use { input ->
            when (name.substringAfterLast('.')) {
                "EXE" -> validMzHeader(input, entry.size)
                "COM" -> entry.size in 1..65280 && input.read() >= 0
                "BAT" -> entry.size in 1..65536 && input.read() in 1..127
                else -> false
            }
        }

    private fun validMzHeader(input: InputStream, size: Long): Boolean {
        if (size < 28) return false
        val header = ByteArray(28)
        DataInputStream(input).readFully(header)
        fun word(offset: Int) = (header[offset].toInt() and 0xff) or
            ((header[offset + 1].toInt() and 0xff) shl 8)
        val lastPageSize = word(2)
        val pages = word(4)
        val headerSize = word(8) * 16
        val relocationCount = word(6)
        val relocationOffset = word(24)
        if (word(0) != 0x5a4d || pages == 0 || lastPageSize >= 512) return false
        val declared = (pages - 1) * 512L + if (lastPageSize == 0) 512 else lastPageSize
        return headerSize.toLong() in 28L until declared && declared <= size &&
            (relocationCount == 0 || (relocationOffset >= 28 && relocationOffset + relocationCount * 4 <= headerSize))
    }

    private fun transfer(input: InputStream, output: OutputStream, limit: Long, crc: CRC32? = null): Long {
        val buffer = ByteArray(32768)
        var size = 0L
        while (true) {
            if (Thread.currentThread().isInterrupted) throw IOException("Import canceled.")
            val read = input.read(buffer)
            if (read < 0) return size
            size += read
            if (size > limit) throw Invalid("The ZIP exceeds the allowed size.")
            crc?.update(buffer, 0, read)
            output.write(buffer, 0, read)
        }
    }
}
