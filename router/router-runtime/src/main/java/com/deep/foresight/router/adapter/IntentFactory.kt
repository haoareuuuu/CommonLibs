package com.deep.foresight.router.adapter

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.deep.foresight.router.core.RouteEntry
import com.deep.foresight.router.core.RouteRequest

/** 由匹配到的 ACTIVITY 路由构造 Intent，统一注入 query/pathParams/extras 与 flags。 */
object IntentFactory {
    fun create(context: Context, request: RouteRequest, entry: RouteEntry, options: NavOptions): Intent {
        val target = Class.forName(entry.className)
        return Intent(context, target).apply {
            request.query.forEach { (k, v) -> putExtra(k, v) }
            request.pathParams.forEach { (k, v) -> putExtra(k, v) }
            putExtras(options.extras)
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (options.flags != 0) addFlags(options.flags)
        }
    }
}
