package com.deep.foresight.common.demo;

import android.os.Bundle;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.deep.foresight.router.XbotRouter;
import com.deep.foresight.router.annotation.Param;
import com.deep.foresight.router.annotation.Route;

@Route(path = "app://demo/java")
public class JavaTargetActivity extends AppCompatActivity {
    @Param(name = "msg")
    public String msg = "";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        XbotRouter.INSTANCE.inject(this);
        TextView tv = new TextView(this);
        tv.setTextSize(18f);
        tv.setPadding(48, 64, 48, 48);
        tv.setText("Java Activity 目标页\n\n@Param 注入结果:\n  msg = \"" + msg
                + "\"\n\n(证明 KSP 同样处理 Java @Route / @Param)");
        setContentView(tv);
    }
}
