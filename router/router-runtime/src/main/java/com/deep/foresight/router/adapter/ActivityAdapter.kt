package com.deep.foresight.router.adapter

import android.content.Context
import com.deep.foresight.router.core.RouteEntry
import com.deep.foresight.router.core.RouteRequest
import com.deep.foresight.router.internal.TopActivityTracker

class ActivityAdapter : RouteAdapter {
    override fun dispatch(context: Context?, request: RouteRequest, entry: RouteEntry, options: NavOptions): Boolean {
        val ctx = context ?: TopActivityTracker.top ?: return false
        ctx.startActivity(IntentFactory.create(ctx, request, entry, options))
        return true
    }
}
