package com.deep.foresight.common.demo

import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.deep.foresight.router.annotation.Route

@Route("app://demo/login")
class LoginActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 64, 48, 48)
        }
        root.addView(TextView(this).apply {
            textSize = 18f
            text = "登录页\n\n（被 LoginInterceptor 重定向到这里）\n登录后再访问 VIP 页就能通过守卫。\n"
        })
        root.addView(Button(this).apply {
            text = "登录并返回"
            isAllCaps = false
            setOnClickListener {
                DemoState.loggedIn = true
                DemoState.log("[Login] 已登录")
                finish()
            }
        })
        setContentView(root)
    }
}
