package com.deep.foresight.common.demo

import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.deep.foresight.router.XbotRouter
import com.deep.foresight.router.annotation.Param
import com.deep.foresight.router.annotation.Route

@Route("app://demo/object")
class ObjectTargetActivity : AppCompatActivity() {
    // 普通 POJO 字段：KSP 生成的注入器走 getString → SerializationService.parseObject 反序列化注入。
    @JvmField @Param("user") var user: DemoUser? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        XbotRouter.inject(this)
        setContentView(TextView(this).apply {
            textSize = 18f
            setPadding(48, 64, 48, 48)
            text = "复杂对象目标页\n\n@Param 自动反序列化注入:\n" +
                "  user = ${user}\n\n" +
                "发送侧: route(\"app://demo/object\").withObject(\"user\", DemoUser(...))\n" +
                "接收侧: @Param var user: DemoUser? 经 SerializationService 还原"
        })
    }
}
