package com.daydreaminger.mediaapp.dev

import android.os.Bundle
import androidx.activity.ComponentActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 仅 debug 构建的取证入口（无界面）。
 *
 * 触发：`adb shell am start -n com.daydreaminger.mediaapp/.dev.ScenarioActivity --es scenario m1_export`。
 * 每个场景把报告写到 `filesDir/reports/<scenario>.txt`（覆盖写）并逐行打到 logcat tag `MediaAppScenario`，
 * 跑完自动 `finish()`。报告用 `adb exec-out run-as com.daydreaminger.mediaapp cat files/reports/<scenario>.txt` 拉取。
 */
class ScenarioActivity : ComponentActivity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scenario = intent?.getStringExtra(EXTRA_SCENARIO).orEmpty()
        scope.launch {
            try {
                ScenarioRunner.run(applicationContext, scenario)
            } finally {
                finish()
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val EXTRA_SCENARIO = "scenario"
    }
}
