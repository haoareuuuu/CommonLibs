package com.deep.foresight.router.compose

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.deep.foresight.router.adapter.NavOptions
import com.deep.foresight.router.adapter.RouteAdapter
import com.deep.foresight.router.core.RouteEntry
import com.deep.foresight.router.core.RouteRequest
import com.deep.foresight.router.internal.TopActivityTracker

/**
 * COMPOSE 目标分发：
 * - 栈顶就是宿主且实现 NavGraphHost → 图内 navigate；
 * - 否则起宿主 Activity 并带上 deep link uri（宿主在 onCreate 读取后自行入图）。
 */
class ComposeAdapter : RouteAdapter {
    override fun dispatch(context: Context?, request: RouteRequest, entry: RouteEntry, options: NavOptions): Boolean {
        val hostClassName = entry.hostClassName ?: return false
        val graphRoute = entry.graphRoute ?: return false
        val args = Bundle().apply {
            request.query.forEach { (k, v) -> putString(k, v) }
            request.pathParams.forEach { (k, v) -> putString(k, v) }
            putAll(options.extras)
        }
        val top = TopActivityTracker.top
        if (top != null && top.javaClass.name == hostClassName && top is NavGraphHost) {
            return (top as NavGraphHost).navigateInGraph(graphRoute, args)
        }
        val ctx = context ?: top ?: return false
        val intent = Intent(ctx, Class.forName(hostClassName)).apply {
            putExtra(EXTRA_ROUTE_URI, request.uri)
            putExtras(args)
            if (ctx !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(intent)
        return true
    }

    companion object { const val EXTRA_ROUTE_URI = "xbot_route_uri" }
}
