package com.deep.foresight.common.demo

import android.app.Application
import com.deep.foresight.common.demo.interceptor.LogInterceptor
import com.deep.foresight.common.demo.service.GsonSerializationService
import com.deep.foresight.router.XbotRouter
import com.deep.foresight.router.compose.XbotComposeRouter

class DemoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        XbotRouter.init(this)               // ServiceLoader 聚合 KSP 生成的路由表
        XbotComposeRouter.install()          // 接入 ComposeAdapter
        XbotRouter.setSerializationService(GsonSerializationService())  // @Param 复杂对象 / withObject 用
        XbotRouter.addInterceptor(LogInterceptor())
        XbotRouter.setNotFoundHandler { req ->
            DemoState.log("[404] 未找到路由: ${req.uri}")
        }
    }
}
