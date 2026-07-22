package com.deep.foresight.common.demo.service

import android.content.Context
import com.deep.foresight.common.demo.DemoState
import com.deep.foresight.router.annotation.Route

/** 实现了 IUserService (继承自 IProvider) → KSP 自动提取提供服务能力，并生成 providerInterfaces 倒排索引。 */
@Route("app://service/user")
class UserServiceImpl : IUserService {
    private var initialized = false

    override fun init(context: Context) {
        initialized = true
        DemoState.log("[Provider init] UserServiceImpl 初始化成功，接收 Context: ${context.javaClass.simpleName}")
    }

    override fun greet(): String = "Hello from UserServiceImpl（Provider 服务，单例缓存，已执行 init=$initialized）"
}
