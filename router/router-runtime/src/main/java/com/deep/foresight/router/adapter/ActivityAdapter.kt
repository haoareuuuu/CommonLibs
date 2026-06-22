package com.deep.foresight.router.adapter

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.deep.foresight.router.core.RouteEntry
import com.deep.foresight.router.core.RouteRequest
import com.deep.foresight.router.internal.TopActivityTracker

class ActivityAdapter : RouteAdapter {
    override fun dispatch(context: Context?, request: RouteRequest, entry: RouteEntry, options: NavOptions): Boolean {
        val target = Class.forName(entry.className)
        val ctx = context ?: TopActivityTracker.top ?: return false
        val intent = Intent(ctx, target).apply {
            request.query.forEach { (k, v) -> putExtra(k, v) }
            request.pathParams.forEach { (k, v) -> putExtra(k, v) }
            putExtras(options.extras)
            if (ctx !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (options.flags != 0) addFlags(options.flags)
        }
        ctx.startActivity(intent)
        return true
    }
}
