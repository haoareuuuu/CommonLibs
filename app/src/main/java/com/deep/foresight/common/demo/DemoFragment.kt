package com.deep.foresight.common.demo

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.deep.foresight.router.annotation.Route

@Route("app://demo/fragment")
class DemoFragment : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val tab = arguments?.getString("tab") ?: "(none)"
        return TextView(requireContext()).apply {
            textSize = 18f
            setPadding(48, 64, 48, 48)
            text = "DemoFragment 已被 FragmentAdapter 装入容器\n\narguments.tab = \"$tab\""
        }
    }
}
