package net.banatech.app.android.otobana.character

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

/**
 * キャラクターのVRMモデルをアプリ内部に保存する。
 * モデルは再配布できないことが多いため、アプリに同梱せずユーザーが端末から読み込む
 */
class CharacterModelStore(private val context: Context) {
    val directory: File get() = File(context.filesDir, DIRECTORY)
    private val modelFile get() = File(directory, FILE_NAME)

    /** 読み込み直しのたびに変わる値。WebViewの再読み込みのきっかけに使う */
    private val _version = MutableStateFlow(currentVersion())
    val version: StateFlow<Long?> = _version.asStateFlow()

    suspend fun import(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        directory.mkdirs()
        val temp = File(directory, "$FILE_NAME.tmp")
        val copied = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { input.copyTo(it) }
            } != null
        }.getOrDefault(false)
        if (copied && temp.renameTo(modelFile)) {
            _version.value = currentVersion()
            true
        } else {
            temp.delete()
            false
        }
    }

    private fun currentVersion(): Long? = modelFile.takeIf { it.exists() }?.lastModified()

    companion object {
        const val DIRECTORY = "models"
        const val FILE_NAME = "model.vrm"
    }
}
