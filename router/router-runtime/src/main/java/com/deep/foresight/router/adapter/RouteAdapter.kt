package com.deep.foresight.router.adapter

import android.content.Context
import com.deep.foresight.router.core.RouteEntry
import com.deep.foresight.router.core.RouteRequest

/** 把一条匹配到的路由落地到具体 UI；返回 true 表示已处理。 */
interface RouteAdapter {
    fun dispatch(context: Context?, request: RouteRequest, entry: RouteEntry, options: NavOptions): Boolean
}
