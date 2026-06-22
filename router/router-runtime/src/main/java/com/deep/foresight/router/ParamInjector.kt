package com.deep.foresight.router

import android.os.Bundle

/** KSP 为每个含 @Param 字段的目标生成 `<TargetFqn>_ParamInjector` 实现。 */
interface ParamInjector {
    fun inject(target: Any, extras: Bundle?)
}
