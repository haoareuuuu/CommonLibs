package com.deep.foresight.router.deeplink

import android.app.Activity
import android.os.Bundle
import com.deep.foresight.router.XbotRouter

/**
 * 外部深链中转页。接入方在自己 manifest 给本 Activity（或其子类）配 intent-filter
 * （scheme / App Link / 浏览器 / 扫码 / Push 跳转），它解析 intent.data → 路由 → 结束自身。
 */
open class RouterDeepLinkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val data = intent?.data?.toString()
        if (!data.isNullOrEmpty()) {
            XbotRouter.route(data).navigation(this)
        }
        finish()
    }
}
