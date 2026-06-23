package com.deep.foresight.common.demo

import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.deep.foresight.router.XbotRouter
import com.deep.foresight.router.annotation.Param
import com.deep.foresight.router.annotation.Route

@Route("app://demo/kotlin/{id}")
class KotlinTargetActivity : AppCompatActivity() {
    @JvmField @Param("id") var id: String = ""
    @JvmField @Param("name") var name: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        XbotRouter.inject(this)
        setContentView(TextView(this).apply {
            textSize = 18f
            setPadding(48, 64, 48, 48)
            text = "Kotlin Activity 目标页\n\n@Param 注入结果:\n" +
                "  id = \"$id\"  (路径参数 {id})\n" +
                "  name = \"$name\"  (query / extras)"
        })
    }
}
