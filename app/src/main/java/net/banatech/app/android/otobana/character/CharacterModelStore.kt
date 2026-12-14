package net.banatech.app.android.otobana.character

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

/** versionは読み込み直すたびに変わる値で、再表示のきっかけに使う */
data class CharacterModel(val path: String, val version: Long)

/**
 * 配布されているMMDモデルのzipをアプリ内部に展開して保存する。
 * モデルは再配布できないことが多いため、アプリに同梱せずユーザーが端末から読み込む
 */
class CharacterModelStore(private val context: Context) {
    val directory: File = File(context.filesDir, "mmd_model")
    private val workDirectory = File(context.filesDir, "mmd_model_tmp")

    private val _model = MutableStateFlow(findModel())
    val model: StateFlow<CharacterModel?> = _model.asStateFlow()

    suspend fun import(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        workDirectory.deleteRecursively()
        val imported = runCatching {
            context.contentResolver.openInputStream(uri)?.use { MmdArchive.extract(it, workDirectory) }
            // 使えるモデルが入っていないzipで、今のモデルを消さないようにする
            MmdArchive.findModel(workDirectory) != null
        }.getOrDefault(false)
        if (imported) {
            directory.deleteRecursively()
            workDirectory.renameTo(directory)
            directory.setLastModified(System.currentTimeMillis())
            _model.value = findModel()
        }
        workDirectory.deleteRecursively()
        imported && _model.value != null
    }

    private fun findModel(): CharacterModel? =
        MmdArchive.findModel(directory)?.let { CharacterModel(it, directory.lastModified()) }
}
