package net.banatech.app.android.otobana.character

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.charset.Charset
import java.util.zip.ZipInputStream

/** 体の動きのVMDと、表情や口の動きだけが別ファイルになっている場合のVMD */
data class MmdMotionFiles(val body: String, val face: String?)

/** 配布されているMMDのモデルやモーションのzipの展開と、中のファイルの検索 */
object MmdArchive {
    fun extract(input: InputStream, destination: File, maxTotalBytes: Long = MAX_TOTAL_BYTES) {
        val root = destination.canonicalFile
        var total = 0L
        // 日本のMMDモデルのzipはファイル名がShift_JISのことが多い（UTF-8の印があるものは自動で判別される）
        ZipInputStream(input.buffered(), Charset.forName("windows-31j")).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val file = File(root, entry.name.replace('\\', '/')).canonicalFile
                // 「../」を含む名前で展開先の外に書き込まれるのを防ぐ
                if (!file.path.startsWith(root.path + File.separator)) throw IOException("不正なパス: ${entry.name}")
                if (entry.isDirectory || file.extension.lowercase() !in ALLOWED_EXTENSIONS) continue
                file.parentFile?.mkdirs()
                file.outputStream().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val read = zip.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > maxTotalBytes) throw IOException("展開後のサイズが大きすぎます")
                        output.write(buffer, 0, read)
                    }
                }
            }
        }
    }

    /** 色違いなどが同梱されている場合は、名前が最も短いものを標準のモデルとみなして先頭に置く */
    fun findModels(root: File): List<String> = findFiles(root, MODEL_EXTENSIONS)

    fun findMotion(root: File): MmdMotionFiles? {
        val contents = findFiles(root, setOf(MOTION_EXTENSION)).map { it to readMotionCounts(File(root, it)) }
        val body = contents.firstOrNull { (_, counts) -> counts.boneFrames > 0 } ?: return null
        // カメラだけのVMDは、体も表情のキーも持たないのでどちらにも当てはまらない
        val face = contents.firstOrNull { (_, counts) -> counts.boneFrames == 0 && counts.morphFrames > 0 }
        return MmdMotionFiles(body.first, face?.first)
    }

    private fun findFiles(root: File, extensions: Set<String>): List<String> = root.walkTopDown()
        .filter { it.isFile && it.extension.lowercase() in extensions }
        .map { it.relativeTo(root).invariantSeparatorsPath }
        .sortedWith(compareBy({ path -> path.count { it == '/' } }, { it.length }, { it }))
        .toList()

    private class MotionCounts(val boneFrames: Int, val morphFrames: Int)

    private fun readMotionCounts(file: File): MotionCounts = RandomAccessFile(file, "r").use { input ->
        fun readCount(position: Long): Int {
            if (position < 0 || position + 4 > input.length()) return 0
            input.seek(position)
            return Integer.reverseBytes(input.readInt())
        }
        val boneFrames = readCount(VMD_HEADER_BYTES)
        MotionCounts(boneFrames, readCount(VMD_HEADER_BYTES + 4 + boneFrames.toLong() * VMD_BONE_FRAME_BYTES))
    }

    private const val MAX_TOTAL_BYTES = 512L * 1024 * 1024
    private const val VMD_HEADER_BYTES = 50L
    private const val VMD_BONE_FRAME_BYTES = 111
    private const val MOTION_EXTENSION = "vmd"
    private val MODEL_EXTENSIONS = setOf("pmx", "pmd")
    // 規約を後から確認できるよう、readmeなどのテキストも残す
    private val ALLOWED_EXTENSIONS = MODEL_EXTENSIONS + MOTION_EXTENSION + setOf("png", "bmp", "jpg", "jpeg", "gif", "tga", "spa", "sph", "txt")
}
