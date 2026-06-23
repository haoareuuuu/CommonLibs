package com.deep.foresight.router.result

import android.content.Intent
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.fragment.app.Fragment

/** headless 中转 fragment：注册 ActivityResultLauncher 发起目标并回传结果，结束后移除自身。 */
class   ResultRelayFragment : Fragment() {
    var pending: Intent? = null
    var onResult: ((Int, Intent?) -> Unit)? = null

    private val launcher = registerForActivityResult(StartActivityForResult()) { result ->
        onResult?.invoke(result.resultCode, result.data)
        if (isAdded) parentFragmentManager.beginTransaction().remove(this).commitAllowingStateLoss()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pending?.let { launcher.launch(it) }
    }

    companion object { const val TAG = "xbot_result_relay" }
}
