package com.deep.foresight.router.core

import android.content.Context
import com.deep.foresight.router.adapter.NavOptions

/**
 * XbotRouter Provider 无 UI 服务的标准生命周期契约。
 * 建议所有以 @Route 提供服务的类实现本接口。
 */
interface IProvider {
    /**
     * 服务被创建并注册进单例池时首次调用。
     * @param context 优先传入 Application Context，保证安全不泄漏。
     */
    fun init(context: Context) {}
}

/**
 * 路由事件响应扩展契约。
 * 若 Provider 希望直接响应 URL 路由动作（如 app://service/track?event=click），可额外实现此接口。
 */
interface RouteHandlerProvider : IProvider {
    /**
     * 当该 Provider 通过 URL route(uri).navigation(context) 被分发触发时调用。
     * @return true 表示执行完毕或接受分发；false 表示处理失败或拒绝分发。
     */
    suspend fun onRoute(context: Context?, request: RouteRequest, options: NavOptions): Boolean = true
}
