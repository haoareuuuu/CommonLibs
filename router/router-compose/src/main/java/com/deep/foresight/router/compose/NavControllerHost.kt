package com.deep.foresight.router.compose

import android.os.Bundle
import androidx.navigation.NavController

/** 宿主 Activity 可用它实现 NavGraphHost：持有当前 NavController 并执行图内跳转。 */
class NavControllerHost : NavGraphHost {
    @Volatile var navController: NavController? = null

    override fun navigateInGraph(route: String, args: Bundle): Boolean {
        val c = navController ?: return false
        c.navigate(route)
        return true
    }
}
