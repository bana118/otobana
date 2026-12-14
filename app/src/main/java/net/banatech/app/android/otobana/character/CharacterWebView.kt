package net.banatech.app.android.otobana.character

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import net.banatech.app.android.otobana.media.NowPlaying
import java.io.File

/**
 * three.jsで描画するMMDモデルを、背景を透過したWebViewで表示する。
 * Composeの中に埋め込むとWebViewの描画が画面に反映されないため、通常のViewとして重ねて使う
 */
@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
class CharacterWebView(context: Context, modelDirectory: File, motionDirectory: File) : WebView(context) {
    private val assetLoader = WebViewAssetLoader.Builder()
        .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
        .addPathHandler("/model/", MmdPathHandler(modelDirectory))
        .addPathHandler("/motion/", MmdPathHandler(motionDirectory))
        .build()

    private var loadedUrl: String? = null
    private var nowPlaying: NowPlaying? = null

    init {
        setBackgroundColor(Color.TRANSPARENT)
        settings.javaScriptEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                Log.d(TAG, "${message.message()} (${message.sourceId()}:${message.lineNumber()})")
                return true
            }
        }
        webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                assetLoader.shouldInterceptRequest(request.url)

            override fun onPageFinished(view: WebView, url: String) = sendPlayback()
        }
    }

    fun load(model: CharacterModel, motion: CharacterMotion?) {
        val url = Uri.parse(STAGE_URL).buildUpon()
            .appendQueryParameter("model", model.path)
            .appendQueryParameter("v", "${model.version}-${motion?.version}")
            .apply {
                motion?.let { appendQueryParameter("motion", it.files.body) }
                motion?.files?.face?.let { appendQueryParameter("face", it) }
            }
            .build().toString()
        if (loadedUrl == url) return
        loadedUrl = url
        loadUrl(url)
    }

    /** モーションを曲の再生位置に合わせるために、再生状態が変わるたびに渡す */
    fun setNowPlaying(value: NowPlaying?) {
        nowPlaying = value
        sendPlayback()
    }

    private fun sendPlayback() {
        val position = (nowPlaying?.currentPositionMs() ?: 0L) / 1000.0
        val playing = nowPlaying?.isPlaying == true
        val speed = nowPlaying?.playbackSpeed ?: 1f
        evaluateJavascript("window.setPlayback?.($position, $playing, $speed)", null)
    }

    /**
     * MMDモデルはWindowsで作られることが多く、テクスチャ名の大文字・小文字が実際のファイルと
     * 食い違っていることがあるため、区別せずに探す
     */
    private class MmdPathHandler(private val root: File) : WebViewAssetLoader.PathHandler {
        override fun handle(path: String): WebResourceResponse? {
            var file = root
            for (name in path.split('/').filter { it.isNotEmpty() }) {
                file = file.listFiles()?.let { children ->
                    children.firstOrNull { it.name == name } ?: children.firstOrNull { it.name.equals(name, ignoreCase = true) }
                } ?: return notFound()
            }
            if (!file.isFile) return notFound()
            val type = when (file.extension.lowercase()) {
                "png" -> "image/png"
                "jpg", "jpeg" -> "image/jpeg"
                "gif" -> "image/gif"
                "bmp", "spa", "sph" -> "image/bmp"
                else -> "application/octet-stream"
            }
            return WebResourceResponse(type, null, file.inputStream())
        }
    }

    private companion object {
        const val TAG = "CharacterWebView"
        const val STAGE_URL = "https://appassets.androidplatform.net/assets/stage/index.html"

        fun notFound() = WebResourceResponse("text/plain", null, 404, "Not Found", emptyMap(), null)
    }
}
