package com.deep.foresight.common.demo

import android.os.Bundle
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import com.deep.foresight.router.XbotRouter
import com.deep.foresight.router.adapter.FragmentAdapter

class FragmentHostActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = FrameLayout(this).apply { id = CONTAINER_ID }
        setContentView(container)
        // 经路由把 Fragment 装入本页容器（演示 FragmentAdapter 分发）
        XbotRouter.route("app://demo/fragment")
            .withInt(FragmentAdapter.KEY_CONTAINER_ID, CONTAINER_ID)
            .withString("tab", "home")
            .navigation(this)
    }

    companion object { private const val CONTAINER_ID = 0x7A000001 }
}
