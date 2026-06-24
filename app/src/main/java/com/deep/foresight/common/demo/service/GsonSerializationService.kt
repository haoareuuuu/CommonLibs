package com.deep.foresight.common.demo.service

import com.deep.foresight.router.core.SerializationService
import com.google.gson.Gson

/**
 * 业务方提供的序列化实现：用 Gson 在 JSON 与对象间互转。
 * router 自身零 JSON 依赖，由 App 在启动时通过 XbotRouter.setSerializationService 注入本实现。
 * parseObject 失败返回 null（契约要求），注入侧据此软失败、保留字段默认值。
 */
class GsonSerializationService(private val gson: Gson = Gson()) : SerializationService {
    override fun <T> parseObject(json: String, clazz: Class<T>): T? =
        runCatching { gson.fromJson(json, clazz) }.getOrNull()

    override fun toJson(instance: Any): String = gson.toJson(instance)
}
