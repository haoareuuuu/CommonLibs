package com.deep.foresight.common.demo

import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.deep.foresight.common.demo.interceptor.LoginInterceptor
import com.deep.foresight.router.annotation.Route

@Route("app://demo/vip", interceptors = [LoginInterceptor::class])
class VipActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(TextView(this).apply {
            textSize = 18f
            setPadding(48, 64, 48, 48)
            text = "VIP 页\n\n能看到这里说明已登录并通过 LoginInterceptor。"
        })
    }
}
