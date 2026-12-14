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
data class CharacterModel(val path: String, val variants: List<String>, val version: Long)

data class CharacterMotion(val name: String, val files: MmdMotionFiles, val version: Long)

/**
 * 配布されているMMDのモデルとモーションのzipをアプリ内部に展開して保存する。
 * 再配布できないことが多いため、アプリに同梱せずユーザーが端末から読み込む
 */
class CharacterModelStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("character", Context.MODE_PRIVATE)
    val modelDirectory: File = File(context.filesDir, "mmd_model")
    val motionDirectory: File = File(context.filesDir, "mmd_motion")

    private val _model = MutableStateFlow(findModel())
    val model: StateFlow<CharacterModel?> = _model.asStateFlow()

    private val _motion = MutableStateFlow(findMotion())
    val motion: StateFlow<CharacterMotion?> = _motion.asStateFlow()

    suspend fun importModel(uri: Uri): Boolean {
        val imported = import(uri, modelDirectory) { MmdArchive.findModels(it).isNotEmpty() }
        if (imported) _model.value = findModel()
        return imported
    }

    suspend fun importMotion(uri: Uri): Boolean {
        val imported = import(uri, motionDirectory) { MmdArchive.findMotion(it) != null }
        if (imported) _motion.value = findMotion()
        return imported
    }

    fun selectVariant(path: String) {
        prefs.edit().putString(KEY_VARIANT, path).apply()
        _model.value = _model.value?.copy(path = path)
    }

    private suspend fun import(uri: Uri, destination: File, isValid: (File) -> Boolean): Boolean = withContext(Dispatchers.IO) {
        val work = File(destination.path + "_tmp")
        work.deleteRecursively()
        // 使えるファイルが入っていないzipで、今のデータを消さないようにする
        val valid = runCatching {
            context.contentResolver.openInputStream(uri)?.use { MmdArchive.extract(it, work) }
            isValid(work)
        }.getOrDefault(false)
        val imported = valid && destination.deleteRecursively() && work.renameTo(destination)
        if (imported) destination.setLastModified(System.currentTimeMillis())
        work.deleteRecursively()
        imported
    }

    private fun findModel(): CharacterModel? {
        val variants = MmdArchive.findModels(modelDirectory)
        // 別のモデルに差し替えた後は、前に選んだ衣装が存在しないことがある
        val path = prefs.getString(KEY_VARIANT, null).takeIf { it in variants } ?: variants.firstOrNull() ?: return null
        return CharacterModel(path, variants, modelDirectory.lastModified())
    }

    private fun findMotion(): CharacterMotion? {
        val files = MmdArchive.findMotion(motionDirectory) ?: return null
        // VMDのファイル名は記号的なことが多いため、配布フォルダの名前があればそちらを見せる
        val name = files.body.substringBefore('/').removeSuffix(".vmd")
        return CharacterMotion(name, files, motionDirectory.lastModified())
    }

    private companion object {
        const val KEY_VARIANT = "model_variant"
    }
}
