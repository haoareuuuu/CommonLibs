package com.deep.foresight.router.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController

/**
 * 包裹 NavHost 并把 NavController 注册给宿主的 NavControllerHost，
 * 使 ComposeAdapter 的图内跳转能驱动它。
 */
@Composable
fun RouterNavHost(
    host: NavControllerHost,
    startDestination: String,
    navController: NavHostController = rememberNavController(),
    builder: NavGraphBuilder.() -> Unit
) {
    DisposableEffect(navController) {
        host.navController = navController
        onDispose { if (host.navController === navController) host.navController = null }
    }
    NavHost(navController = navController, startDestination = startDestination, builder = builder)
}
