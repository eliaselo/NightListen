package com.elajazz.nightlisten

import java.io.File
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class NaturalVoicesTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private fun archive(vararg things: Pair<String, ByteArray>) = temporary.newFile().also { file ->
        TarArchiveOutputStream(BZip2CompressorOutputStream(file.outputStream())).use { tar ->
            things.forEach { (name, bytes) ->
                tar.putArchiveEntry(TarArchiveEntry(name).apply { size = bytes.size.toLong() })
                tar.write(bytes)
                tar.closeArchiveEntry()
            }
        }
    }

    @Test
    fun findsEveryVoiceByItsId() {
        assertEquals(10, NaturalVoices.all.map { it.id }.toSet().size)
        assertEquals(10, NaturalVoices.all.map { it.name }.toSet().size)
        assertEquals((0..9).toList(), NaturalVoices.all.map { it.number })
        NaturalVoices.all.forEach { assertEquals(it, NaturalVoices.find(it.id)) }
        listOf("", "natural|", "natural|10", "com.google.android.tts|en-us-x-sfg-local").forEach {
            assertNull(it, NaturalVoices.find(it))
        }
    }

    @Test
    fun writesSoundThatCanBeRead() {
        val (samples, rate) = Wav.read(NaturalVoices.wav(floatArrayOf(0f, 0.5f, -1f, 3f), 44_100))!!
        assertEquals(44_100, rate)
        assertArrayEquals(shortArrayOf(0, 16_383, -32_767, 32_767), samples)
    }

    @Test
    fun unpacksOnlyTheFilesItKnows() = runBlocking {
        val big = ByteArray(300_000) { (it * 7).toByte() }
        val packed = archive("voices/voice.bin" to big, "voices/README.md" to big, "../../tts.json" to byteArrayOf(1, 2))
        val folder = temporary.newFolder()
        NaturalVoices.unpack(packed, folder, setOf("voice.bin", "tts.json")) {}
        assertEquals(setOf("voice.bin", "tts.json"), folder.list()!!.toSet())
        assertArrayEquals(big, File(folder, "voice.bin").readBytes())
    }

    @Test
    fun aCutArchiveIsAnError() {
        val packed = archive("voice.bin" to ByteArray(300_000) { (it * it).toByte() })
        packed.writeBytes(packed.readBytes().let { it.copyOf(it.size / 2) })
        val folder = temporary.newFolder()
        assertThrows(IOException::class.java) {
            runBlocking { NaturalVoices.unpack(packed, folder, setOf("voice.bin")) {} }
        }
        assertTrue(packed.exists())
    }
}
