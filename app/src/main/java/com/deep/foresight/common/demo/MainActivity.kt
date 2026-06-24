package com.deep.foresight.common.demo

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.deep.foresight.common.demo.service.IUserService
import com.deep.foresight.router.XbotRouter
import com.deep.foresight.common.R

class MainActivity : AppCompatActivity() {

    private val logListener: (String) -> Unit = { text ->
        runOnUiThread {
            findViewById<TextView>(R.id.log_view).text =
                if (text.isEmpty()) "日志已清空" else text
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        val menu = findViewById<LinearLayout>(R.id.menu_container)
        samples().forEach { (title, action) ->
            menu.addView(Button(this).apply {
                text = title
                isAllCaps = false
                setOnClickListener { action() }
            })
        }
    }

    override fun onResume() { super.onResume(); DemoState.addListener(logListener) }
    override fun onPause() { super.onPause(); DemoState.removeListener(logListener) }

    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()

    private fun samples(): List<Pair<String, () -> Unit>> = listOf(
        "1. 基础跳转 → Kotlin 页" to {
            XbotRouter.route("app://demo/kotlin/1").navigation(this)
        },
        "2. 带参 + @Param 注入（id 路径参 + name query）" to {
            XbotRouter.route("app://demo/kotlin/42").withString("name", "Ada").navigation(this)
        },
        "3. withFlags(CLEAR_TOP) 跳转" to {
            XbotRouter.route("app://demo/kotlin/3")
                .withString("name", "withFlags")
                .withFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .navigation(this)
        },
        "4. Java 页面跳转 + @Param" to {
            XbotRouter.route("app://demo/java").withString("msg", "hi from Kotlin").navigation(this)
        },
        "5. Fragment 分发（router_container_id）" to {
            startActivity(Intent(this, FragmentHostActivity::class.java))
        },
        "6. Compose 跨 Activity 跳转 → Detail" to {
            XbotRouter.route("app://demo/compose/detail?from=main").navigation(this)
        },
        "7. Compose 入图首页（页内再图内跳转）" to {
            XbotRouter.route("app://demo/compose/home").navigation(this)
        },
        "8. 求结果跳转 navigationForResult" to {
            XbotRouter.route("app://demo/result?title=pick").navigationForResult(this) { code, data ->
                val picked = data?.getStringExtra("picked")
                DemoState.log("[Result] code=$code picked=$picked")
                toast("结果回调: code=$code, picked=$picked")
            }
        },
        "9. Provider 服务 service<IUserService>()" to {
            val svc = XbotRouter.service<IUserService>("app://service/user")
            DemoState.log("[Provider] greet() = ${svc?.greet()}")
            toast(svc?.greet() ?: "未找到服务")
        },
        "10. 单路由拦截器（登录守卫）→ VIP" to {
            XbotRouter.route("app://demo/vip").navigation(this)
        },
        "10b. 切换登录状态" to {
            DemoState.loggedIn = !DemoState.loggedIn
            DemoState.log("[Login] loggedIn = ${DemoState.loggedIn}")
            toast("loggedIn = ${DemoState.loggedIn}")
        },
        "11. 单路由 fallback（无容器 Fragment → 降级 Kotlin 页）" to {
            XbotRouter.route("app://demo/needContainer").navigation(this)
        },
        "12. 全局 404（未注册路由）" to {
            XbotRouter.route("app://nope/route").navigation(this)
        },
        "13a. 开启服务端重映射/禁用表" to {
            XbotRouter.setRemap(
                mapOf(
                    "app://demo/remapSrc" to "app://demo/java",
                    "app://demo/blocked" to null
                )
            )
            DemoState.log("[Remap] 已设置: remapSrc→java, blocked→禁用")
            toast("remap 已开启")
        },
        "13b. 路由 remapSrc（应改跳 Java 页）" to {
            XbotRouter.route("app://demo/remapSrc").withString("msg", "via remap").navigation(this)
        },
        "13c. 路由 blocked（应被禁用 → 404）" to {
            XbotRouter.route("app://demo/blocked").navigation(this)
        },
        "14. H5 → 原生（RouterJsBridge）" to {
            XbotRouter.route("app://demo/web").navigation(this)
        },
        "15. 外部深链（模拟 VIEW Intent）" to {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("app://demo/kotlin/99?name=deeplink")))
        },
        "16. 复杂对象传递（withObject + @Param 自动注入）" to {
            val user = DemoUser("Ada", 30, listOf("vip", "beta"))
            DemoState.log("[Object] 发送 user = $user")
            XbotRouter.route("app://demo/object").withObject("user", user).navigation(this)
        },
        "清空日志" to { DemoState.clear() }
    )
}
