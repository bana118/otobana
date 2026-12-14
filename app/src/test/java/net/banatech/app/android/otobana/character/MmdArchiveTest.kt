package net.banatech.app.android.otobana.character

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class MmdArchiveTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val destination by lazy { File(temporary.root, "model") }

    private fun zip(vararg names: String, charset: String = "windows-31j", size: Int = 1) = ByteArrayOutputStream().also { output ->
        ZipOutputStream(output, Charset.forName(charset)).use { zip ->
            names.forEach {
                zip.putNextEntry(ZipEntry(it))
                zip.write(ByteArray(size))
            }
        }
    }.toByteArray().inputStream()

    @Test
    fun `Shift_JISのファイル名を展開できる`() {
        MmdArchive.extract(zip("モデル/標準.pmx", "モデル/t/顔.png"), destination)
        assertTrue(File(destination, "モデル/t/顔.png").isFile)
        assertEquals("モデル/標準.pmx", MmdArchive.findModel(destination))
    }

    @Test
    fun `UTF-8のファイル名を展開できる`() {
        MmdArchive.extract(zip("モデル/標準.pmx", charset = "UTF-8"), destination)
        assertEquals("モデル/標準.pmx", MmdArchive.findModel(destination))
    }

    @Test
    fun `複数のモデルがあれば名前の短いものを選ぶ`() {
        MmdArchive.extract(zip("a/model_star.pmx", "a/model.pmx"), destination)
        assertEquals("a/model.pmx", MmdArchive.findModel(destination))
    }

    @Test
    fun `関係のない種類のファイルは展開しない`() {
        MmdArchive.extract(zip("a/tool.exe", "a/readme.txt"), destination)
        assertFalse(File(destination, "a/tool.exe").exists())
        assertTrue(File(destination, "a/readme.txt").isFile)
        assertNull(MmdArchive.findModel(destination))
    }

    @Test
    fun `展開先の外には書き込まない`() {
        assertThrows(IOException::class.java) { MmdArchive.extract(zip("../outside.png"), destination) }
        assertFalse(File(temporary.root, "outside.png").exists())
    }

    @Test
    fun `大きすぎるzipは中断する`() {
        assertThrows(IOException::class.java) { MmdArchive.extract(zip("a.pmx", size = 100), destination, maxTotalBytes = 50) }
    }
}
