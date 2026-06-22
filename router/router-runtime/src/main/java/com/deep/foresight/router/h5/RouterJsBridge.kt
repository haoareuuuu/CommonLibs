package com.deep.foresight.router.h5

import android.webkit.JavascriptInterface
import com.deep.foresight.router.XbotRouter

/**
 * H5→原生 桥。两种用法：
 * 1) `webView.addJavascriptInterface(RouterJsBridge(), RouterJsBridge.DEFAULT_JS_NAME)`，
 *    H5 调 `window.XbotRouter.route("app://...")`。
 * 2) 在 `WebViewClient.shouldOverrideUrlLoading` 里调 `handleUrl(url)`，命中本 scheme 即路由。
 *
 * 只做路由分发，不做通用 JS↔Native 方法调用。
 */
class RouterJsBridge(private val scheme: String = "app") {

    @JavascriptInterface
    fun route(uri: String) {
        XbotRouter.route(uri).navigation()
    }

    /** 命中本 scheme 则路由并返回 true（表示已被本桥消费）。 */
    fun handleUrl(url: String): Boolean {
        if (!url.startsWith("$scheme://")) return false
        XbotRouter.route(url).navigation()
        return true
    }

    companion object {
        const val DEFAULT_JS_NAME = "XbotRouter"
    }
}
