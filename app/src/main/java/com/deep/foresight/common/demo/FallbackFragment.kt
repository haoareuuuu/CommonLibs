package com.deep.foresight.common.demo

import androidx.fragment.app.Fragment
import com.deep.foresight.router.annotation.Route

/**
 * 故意没有容器可落：从「无 router_container_id」的上下文路由它 → FragmentAdapter 返回 false
 * → Dispatcher 得 Failure → 自动降级到 fallback 路由（Kotlin 页）。
 */
@Route("app://demo/needContainer", fallback = "app://demo/kotlin/0")
class FallbackFragment : Fragment()
