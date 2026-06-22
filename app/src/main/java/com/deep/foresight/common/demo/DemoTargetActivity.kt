package com.deep.foresight.common.demo

import android.app.Activity
import com.deep.foresight.router.annotation.Param
import com.deep.foresight.router.annotation.Route

@Route("app://demo/target")
class DemoTargetActivity : Activity() {
    @JvmField @Param("id") var id: String = ""
}
