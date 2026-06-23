package com.deep.foresight.common.demo.service

import com.deep.foresight.router.annotation.Route

/** 无父类 → KSP 推断为 PROVIDER；XbotRouter.service() 经 ProviderCache 单例缓存。 */
@Route("app://service/user")
class UserServiceImpl : IUserService {
    override fun greet(): String = "Hello from UserServiceImpl（Provider 服务，单例缓存）"
}
