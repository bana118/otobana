package net.banatech.app.android.otobana.character

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.charset.Charset
import java.util.zip.ZipInputStream

/** 配布されているMMDモデルのzipの展開と、中のモデルファイルの検索 */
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

    // 色違いなどが同梱されている場合は、名前が最も短いものを標準のモデルとみなす
    fun findModel(root: File): String? = root.walkTopDown()
        .filter { it.isFile && it.extension.lowercase() in MODEL_EXTENSIONS }
        .map { it.relativeTo(root).invariantSeparatorsPath }
        .minWithOrNull(compareBy({ path -> path.count { it == '/' } }, { it.length }, { it }))

    private const val MAX_TOTAL_BYTES = 512L * 1024 * 1024
    private val MODEL_EXTENSIONS = setOf("pmx", "pmd")
    // 規約を後から確認できるよう、readmeなどのテキストも残す
    private val ALLOWED_EXTENSIONS = MODEL_EXTENSIONS + setOf("png", "bmp", "jpg", "jpeg", "gif", "tga", "spa", "sph", "txt")
}
