package dev.agent.demo;

import android.inputmethodservice.InputMethodService;
import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Test-APK-only real docked IME; never packaged in the release app. */
public class TestKeyboard extends InputMethodService {
  @Override public boolean onEvaluateFullscreenMode() { return false; }
  @Override public View onCreateInputView() {
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    int height = (int)(280 * getResources().getDisplayMetrics().density);
    root.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height));
    root.setBackgroundColor(Color.rgb(20, 27, 40));
    TextView title = new TextView(this); title.setText("Runtime QA · 完整键盘"); title.setTextColor(Color.WHITE); title.setTextSize(16);
    title.setPadding(20, 20, 20, 20); root.addView(title);
    for (String text : new String[]{"你好", "这是本地输入", "收起键盘"}) {
      Button key = new Button(this); key.setText(text);
      key.setOnClickListener(v -> { if (text.equals("收起键盘")) requestHideSelf(0); else if (getCurrentInputConnection() != null) getCurrentInputConnection().commitText(text, 1); });
      root.addView(key);
    }
    return root;
  }
}
