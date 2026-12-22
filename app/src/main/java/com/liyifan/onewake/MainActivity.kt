// [INPUT]: 依赖 android.app.Activity 与 android.widget.TextView、strings.xml 的 app_name
// [OUTPUT]: 提供 MainActivity，M1 最小可启动空壳
// [POS]: app 模块唯一的 Activity。M2 替换为 Compose UI 与响铃路由；当前只显示应用名证明壳可安装。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val paddingPx = (PADDING_DP * resources.displayMetrics.density).toInt()
        val label = TextView(this).apply {
            text = getString(R.string.app_name)
            textSize = TEXT_SIZE_SP
            setPadding(paddingPx, paddingPx, paddingPx, paddingPx)
        }
        setContentView(label)
    }

    private companion object {
        const val TEXT_SIZE_SP = 24f
        const val PADDING_DP = 48f
    }
}
