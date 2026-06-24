package com.deep.foresight.router.core

/**
 * 序列化服务：由业务方提供实现（如 Gson 封装），router 自身不依赖任何 JSON 库。
 * 用于 @Param 普通 POJO 字段的注入反序列化，以及 Navigation.withObject 的序列化。
 */
interface SerializationService {
    /** JSON 反序列化为对象；失败或不支持时返回 null。 */
    fun <T> parseObject(json: String, clazz: Class<T>): T?

    /** 对象序列化为 JSON 字符串。 */
    fun toJson(instance: Any): String
}
