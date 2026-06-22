package com.deep.foresight.router.compose

import android.os.Bundle

/**
 * 由「持有 NavController 的宿主 Activity」实现：用自己的 NavController 执行图内跳转。
 * 这样路由库无需依赖 Navigation/Compose——宿主自行落地。
 */
interface NavGraphHost {
    /** 图内跳转到 route，成功返回 true。 */
    fun navigateInGraph(route: String, args: Bundle): Boolean
}
