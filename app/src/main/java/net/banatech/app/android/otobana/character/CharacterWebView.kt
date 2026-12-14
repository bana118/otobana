package net.banatech.app.android.otobana.character

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import java.io.File

/**
 * three-vrmで描画するキャラクターを、背景を透過したWebViewで表示する。
 * Composeの中に埋め込むとWebViewの描画が画面に反映されないため、通常のViewとして重ねて使う
 */
@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
class CharacterWebView(context: Context, modelDirectory: File) : WebView(context) {
    private val assetLoader = WebViewAssetLoader.Builder()
        .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
        .addPathHandler("/model/", WebViewAssetLoader.InternalStoragePathHandler(context, modelDirectory))
        .build()

    private var loadedVersion: Long? = null
    private var dance = "groove"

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
        }
    }

    fun loadModel(version: Long) {
        if (loadedVersion == version) return
        loadedVersion = version
        // 同じファイル名でもモデルを差し替えたら読み直すよう、更新日時をクエリに付ける
        loadUrl("$DANCER_URL?model=/model/${CharacterModelStore.FILE_NAME}&dance=$dance&v=$version")
    }

    fun setDance(name: String) {
        dance = name
        evaluateJavascript("window.otobana&&otobana.setDance('$name')", null)
    }

    fun setAudio(bass: Float, energy: Float, isPlaying: Boolean) {
        evaluateJavascript("window.otobana&&otobana.setAudio($bass,$energy,$isPlaying)", null)
    }

    private companion object {
        const val TAG = "CharacterWebView"
        const val DANCER_URL = "https://appassets.androidplatform.net/assets/dancer/index.html"
    }
}
