package com.deep.foresight.router.adapter

import android.content.Context
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import com.deep.foresight.router.core.RouteEntry
import com.deep.foresight.router.core.RouteRequest
import com.deep.foresight.router.internal.TopActivityTracker

/** options.extras 里放 int 键 "router_container_id" 指定容器；缺省返回 false。 */
class FragmentAdapter : RouteAdapter {
    override fun dispatch(context: Context?, request: RouteRequest, entry: RouteEntry, options: NavOptions): Boolean {
        val activity = (context as? FragmentActivity) ?: (TopActivityTracker.top as? FragmentActivity) ?: return false
        val containerId = options.extras.getInt(KEY_CONTAINER_ID, 0)
        if (containerId == 0) return false
        val fragment = (Class.forName(entry.className).getDeclaredConstructor().newInstance() as Fragment).apply {
            arguments = options.extras
        }
        activity.supportFragmentManager.beginTransaction()
            .replace(containerId, fragment)
            .commitAllowingStateLoss()
        return true
    }

    companion object { const val KEY_CONTAINER_ID = "router_container_id" }
}
