package com.deep.foresight.common.demo

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.deep.foresight.router.XbotRouter
import com.deep.foresight.router.annotation.Param
import com.deep.foresight.router.annotation.Route

@Route("app://demo/result")
class ResultActivity : AppCompatActivity() {
    @JvmField @Param("title") var title: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        XbotRouter.inject(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 64, 48, 48)
        }
        root.addView(TextView(this).apply {
            textSize = 18f
            text = "求结果页（title = \"$title\"）\n选一个结果回传给调用方:\n"
        })
        root.addView(Button(this).apply {
            text = "返回 OK + 数据"
            isAllCaps = false
            setOnClickListener {
                setResult(Activity.RESULT_OK, Intent().putExtra("picked", "用户选择了 A"))
                finish()
            }
        })
        root.addView(Button(this).apply {
            text = "返回 CANCELED"
            isAllCaps = false
            setOnClickListener {
                setResult(Activity.RESULT_CANCELED)
                finish()
            }
        })
        setContentView(root)
    }
}
