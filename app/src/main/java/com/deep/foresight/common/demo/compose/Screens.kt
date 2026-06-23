package com.deep.foresight.common.demo.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.deep.foresight.router.XbotRouter
import com.deep.foresight.router.annotation.Route

@Route(path = "app://demo/compose/home", host = ComposeHostActivity::class, graphRoute = "home")
@Composable
fun HomeScreen() {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Compose HomeScreen（图内起点）")
        Button(onClick = { XbotRouter.route("app://demo/compose/detail").navigation() }) {
            Text("图内跳转 Detail（栈顶即宿主 → navController.navigate）")
        }
    }
}

@Route(path = "app://demo/compose/detail", host = ComposeHostActivity::class, graphRoute = "detail")
@Composable
fun DetailScreen() {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Compose DetailScreen")
        Text("从首页跨 Activity 路由 app://demo/compose/detail 会直接落到这里。")
    }
}
