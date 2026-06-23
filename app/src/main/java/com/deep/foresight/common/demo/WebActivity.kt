package com.deep.foresight.common.demo

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AppCompatActivity
import com.deep.foresight.router.annotation.Route
import com.deep.foresight.router.h5.RouterJsBridge

@Route("app://demo/web")
class WebActivity : AppCompatActivity() {
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val web = WebView(this)
        setContentView(web)
        web.settings.javaScriptEnabled = true
        // 方式一：JS 接口，H5 调 window.XbotRouter.route(...)
        web.addJavascriptInterface(RouterJsBridge(), RouterJsBridge.DEFAULT_JS_NAME)
        // 方式二：拦截 app:// scheme
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                RouterJsBridge().handleUrl(request.url.toString())
        }
        web.loadDataWithBaseURL(null, HTML, "text/html", "utf-8", null)
    }

    companion object {
        private val HTML = """
            <html><body style="font-family:sans-serif;padding:24px;font-size:18px">
            <h3>H5 页面</h3>
            <button onclick="XbotRouter.route('app://demo/kotlin/7?name=fromH5')">
              JS 接口跳 Kotlin 页
            </button>
            <br/><br/>
            <a href="app://demo/java?msg=fromH5Link">
              scheme 链接跳 Java 页（被 shouldOverrideUrlLoading 拦截）
            </a>
            </body></html>
        """.trimIndent()
    }
}
