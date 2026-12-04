package com.ac.homealone

import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GameArchiveTest {
    @get:Rule val folder = TemporaryFolder()

    private val com = byteArrayOf(0xb8.toByte(), 0, 0x4c, 0xcd.toByte(), 0x21)

    @Test
    fun changesOnlyTheRolandAudioModeInThePersonalGameConfig() {
        val input = zip("GAME/GO.COM" to com, "GAME/HA.CFG" to byteArrayOf(4, 8, 1, 0),
            "OTHER/HA.CFG" to byteArrayOf(4, 8, 1, 0))
        val output = File(folder.root, "game.zip")
        GameArchive.install(input, "GAME/GO.COM", output, useAdLib = true)
        ZipFile(output).use {
            assertArrayEquals(byteArrayOf(4, 4, 1, 0),
                it.getInputStream(it.getEntry("GAME/HA.CFG")).readBytes())
            assertArrayEquals(byteArrayOf(4, 8, 1, 0),
                it.getInputStream(it.getEntry("OTHER/HA.CFG")).readBytes())
        }
    }

    @Test
    fun normalizesFilesAndCreatesAutostart() {
        val zip = zip("go.com" to com, "data/level.dat" to byteArrayOf(1, 2))
        val installed = File(folder.root, "game.zip")
        assertEquals(listOf("GO.COM"), GameArchive.executables(zip))
        GameArchive.install(zip, "GO.COM", installed)
        ZipFile(installed).use {
            assertArrayEquals(com, it.getInputStream(it.getEntry("GO.COM")).readBytes())
            assertEquals("@ECHO OFF\r\nGO.COM\r\n",
                it.getInputStream(it.getEntry("DOSBOX.BAT")).bufferedReader().readText())
            assertEquals(2L, it.getEntry("DATA/LEVEL.DAT").size)
        }
    }

    @Test
    fun startsNestedBatchInItsOwnDirectory() {
        val zip = zip("one/sub/go.bat" to "ECHO READY".toByteArray(), "two/go.bat" to "ECHO TWO".toByteArray())
        val installed = File(folder.root, "game.zip")
        assertEquals(listOf("ONE/SUB/GO.BAT", "TWO/GO.BAT"), GameArchive.executables(zip))
        GameArchive.install(zip, "ONE/SUB/GO.BAT", installed)
        ZipFile(installed).use {
            assertEquals("@ECHO OFF\r\nCD \\ONE\\SUB\r\nCALL GO.BAT\r\n",
                it.getInputStream(it.getEntry("DOSBOX.BAT")).bufferedReader().readText())
        }
    }

    @Test
    fun unwrapsLongOuterFolderAndKeepsCompanionPaths() {
        val zip = zip("Home Alone/GO.COM" to com, "Home Alone/DATA/LEVEL.DAT" to byteArrayOf(1))
        val installed = File(folder.root, "game.zip")
        assertEquals(listOf("HOME ALONE/GO.COM"), GameArchive.executables(zip))
        GameArchive.install(zip, "HOME ALONE/GO.COM", installed)
        ZipFile(installed).use {
            assertEquals(1L, it.getEntry("DATA/LEVEL.DAT").size)
            assertArrayEquals(com, it.getInputStream(it.getEntry("GO.COM")).readBytes())
        }
    }

    @Test
    fun ignoresAccessoriesWithoutLosingNestedGame() {
        val input = zip("Home Alone/GO.COM" to com, "Home Alone/DATA.DAT" to com,
            "DOSBOX.CONF" to com, "Home Alone/DOSBOX.BAT" to com,
            "Home Alone/AUTOBOOT.DBP" to com, "BONUS.ZIP" to com, "DISK.IMG" to com)
        val output = File(folder.root, "game.zip")
        assertEquals(listOf("HOME ALONE/GO.COM"), GameArchive.executables(input))
        GameArchive.install(input, "HOME ALONE/GO.COM", output)
        ZipFile(output).use {
            assertEquals(setOf("GO.COM", "DATA.DAT", "DOSBOX.BAT"),
                it.entries().asSequence().map { entry -> entry.name }.toSet())
            assertEquals("@ECHO OFF\r\nGO.COM\r\n",
                it.getInputStream(it.getEntry("DOSBOX.BAT")).bufferedReader().readText())
        }
    }

    @Test
    fun imageOnlyArchiveExplainsWhichFileWasSkipped() {
        val input = zip("DISK.IMG" to com)
        val error = assertThrows(GameArchive.Invalid::class.java) { GameArchive.executables(input) }
        org.junit.Assert.assertTrue(error.message.orEmpty().contains("DISK.IMG"))
    }

    @Test
    fun bundledGameBootScriptExitsAfterTheProgramReturns() {
        val input = zip("GAME/HA.COM" to com)
        val output = File(folder.root, "game.zip")
        GameArchive.install(input, "GAME/HA.COM", output, exitOnReturn = true)
        ZipFile(output).use {
            assertEquals("@ECHO OFF\r\nCD \\GAME\r\nHA.COM\r\nEXIT\r\n",
                it.getInputStream(it.getEntry("DOSBOX.BAT")).bufferedReader().readText())
        }
    }

    @Test
    fun rejectsUnsafeAmbiguousAndReservedPaths() {
        for (path in listOf("../escape", "/absolute", "C:/file", "dir\\file", "d/../x",
            "go.COM", "GO.COM/child")) {
            assertThrows(path, GameArchive.Invalid::class.java) {
                GameArchive.executables(zip("GO.COM" to com, path to byteArrayOf(1)))
            }
        }
    }

    @Test
    fun rejectsMissingAndInvalidExecutables() {
        for (name in listOf("README.TXT", "GAME.EXE")) {
            assertThrows(GameArchive.Invalid::class.java) {
                GameArchive.executables(zip(name to com))
            }
        }
    }

    @Test
    fun acceptsDosMzHeaderButRejectsTruncation() {
        val mz = ByteArray(33).apply {
            this[0] = 'M'.code.toByte()
            this[1] = 'Z'.code.toByte()
            this[2] = size.toByte()
            this[4] = 1
            this[8] = 2
            this[32] = 0xc3.toByte()
        }
        assertEquals(listOf("GAME.EXE"), GameArchive.executables(zip("game.exe" to mz)))
        assertThrows(GameArchive.Invalid::class.java) {
            GameArchive.executables(zip("game.exe" to mz.copyOf(32)))
        }
    }

    @Test
    fun rejectsTooManyFiles() {
        val input = folder.newFile()
        ZipOutputStream(input.outputStream()).use { out ->
            repeat(2049) {
                out.putNextEntry(ZipEntry("F$it"))
                out.closeEntry()
            }
        }
        assertThrows(GameArchive.Invalid::class.java) { GameArchive.executables(input) }
    }

    @Test
    fun rejectsOversizedUnpackedEntry() {
        val input = folder.newFile()
        ZipOutputStream(input.outputStream()).use { out ->
            out.putNextEntry(ZipEntry("DATA.BIN"))
            val chunk = ByteArray(1024 * 1024)
            repeat(65) { out.write(chunk) }
            out.closeEntry()
        }
        assertThrows(GameArchive.Invalid::class.java) { GameArchive.executables(input) }
    }

    @Test
    fun corruptMemberCannotReplacePreviousImport() {
        val input = zip("GO.COM" to com, "DATA.BIN" to byteArrayOf(11, 12, 13))
        val output = File(folder.root, "game.zip")
        GameArchive.install(input, "GO.COM", output)
        val previous = output.readBytes()
        // Stored entry data starts after its 30-byte local header and its filename.
        val damaged = input.readBytes()
        damaged[30 + "GO.COM".length] = 0x1
        input.writeBytes(damaged)
        assertThrows(GameArchive.Invalid::class.java) { GameArchive.install(input, "GO.COM", output) }
        assertArrayEquals(previous, output.readBytes())
        assertFalse(folder.root.listFiles()!!.any { it.name.startsWith("dos-install-") })
    }

    private fun zip(vararg entries: Pair<String, ByteArray>): File = folder.newFile().also { file ->
        ZipOutputStream(file.outputStream()).use { out ->
            for ((name, data) in entries) {
                val entry = ZipEntry(name).apply {
                    method = ZipEntry.STORED
                    size = data.size.toLong()
                    crc = CRC32().also { it.update(data) }.value
                }
                out.putNextEntry(entry)
                out.write(data)
                out.closeEntry()
            }
        }
    }
}
