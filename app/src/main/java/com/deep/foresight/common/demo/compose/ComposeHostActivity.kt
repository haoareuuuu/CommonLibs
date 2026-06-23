package com.deep.foresight.common.demo.compose

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.navigation.compose.composable
import com.deep.foresight.router.compose.ComposeAdapter
import com.deep.foresight.router.compose.NavControllerHost
import com.deep.foresight.router.compose.NavGraphHost
import com.deep.foresight.router.compose.RouterNavHost

/** Compose 宿主：持有 NavControllerHost 并实现 NavGraphHost，供 ComposeAdapter 图内跳转。 */
class ComposeHostActivity : ComponentActivity(), NavGraphHost {
    private val navHost = NavControllerHost()

    override fun navigateInGraph(route: String, args: Bundle) = navHost.navigateInGraph(route, args)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 跨 Activity 进来时带了 EXTRA_ROUTE_URI；据此决定起始目的地
        val uri = intent.getStringExtra(ComposeAdapter.EXTRA_ROUTE_URI)
        val start = if (uri?.contains("detail") == true) "detail" else "home"
        setContent {
            RouterNavHost(host = navHost, startDestination = start) {
                composable("home") { HomeScreen() }
                composable("detail") { DetailScreen() }
            }
        }
    }
}
