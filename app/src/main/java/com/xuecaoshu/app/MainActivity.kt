package com.xuecaoshu.app

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.xuecaoshu.app.data.Store
import com.xuecaoshu.app.ui.BookScreen
import com.xuecaoshu.app.ui.HomeScreen
import com.xuecaoshu.app.ui.Ink
import com.xuecaoshu.app.ui.SettingsScreen
import com.xuecaoshu.app.ui.StudyScreen
import com.xuecaoshu.app.ui.HandwritingScreen
import com.xuecaoshu.app.ui.XuecaoshuTheme

/** 页面深度：数字越大表示层级越深，用来判断转场方向 */
private fun depthOf(s: Screen): Int = when (s) {
    Screen.HOME -> 0
    Screen.HANDWRITE -> 2
    else -> 1
}

enum class Screen { HOME, BOOK, SETTINGS, STUDY, HANDWRITE }

class MainActivity : ComponentActivity() {
    override fun onPause() {
        super.onPause()
        runCatching { AppState.flush() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Feedback.init(applicationContext)
        CrashLog.install(applicationContext)
        if (!AppState.ready) {
            AppState.init(Store(applicationContext))
        }
        Feedback.configure(AppState.settings.soundLevel, AppState.settings.vibrateLevel)
        setContent {
            val dark = AppState.settings.darkTheme
            val regular = AppState.settings.regularFont
            XuecaoshuTheme(dark = dark, regularFont = regular) {
                val p = Ink.palette
                var screen by remember { mutableStateOf(Screen.HOME) }
                val scope = rememberCoroutineScope()
                // 从哪张字表进的手写练习：退出时回到同一张
                var bookList by remember { mutableStateOf<String?>(null) }

                val view = LocalView.current
                SideEffect {
                    val window = (view.context as? Activity)?.window ?: return@SideEffect
                    WindowCompat.getInsetsController(window, view).apply {
                        isAppearanceLightStatusBars = !dark
                        isAppearanceLightNavigationBars = !dark
                    }
                }

                Surface(modifier = Modifier.fillMaxSize(), color = p.bg) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            // 只用状态栏/导航栏的边距，不含输入法——否则键盘一弹整个界面会被压扁
                            .windowInsetsPadding(WindowInsets.systemBars)
                    ) {
                        // 平板横屏有 1280dp 宽，内容限到 760dp 居中，避免整屏被拉得太散
                        Box(
                            Modifier.align(Alignment.Center)
                                .widthIn(max = 760.dp)
                                .fillMaxHeight()
                        ) {
                        AnimatedContent(
                            targetState = screen,
                            transitionSpec = {
                                // 按页面层级判断前进/后退：往深处走是前进，往浅处走是后退。
                                // 只看目标页会出错——字库既可能从首页进（前进），
                                // 也可能从手写页退回（后退）。
                                val back = depthOf(targetState) < depthOf(initialState)
                                val dir = if (back) -1 else 1
                                (
                                    fadeIn(tween(200)) +
                                        slideInHorizontally(tween(240)) { dir * it / 8 }
                                    ).togetherWith(
                                    fadeOut(tween(160)) +
                                        slideOutHorizontally(tween(240)) { -dir * it / 10 }
                                )
                            },
                            label = "screen"
                        ) { current ->
                        when (current) {
                            Screen.HOME -> HomeScreen(
                                onStartStudy = { mode ->
                                    AppState.startSession(mode)
                                    screen = Screen.STUDY
                                },
                                onOpenBook = { screen = Screen.BOOK },
                                onOpenSettings = { screen = Screen.SETTINGS }
                            )

                            Screen.BOOK -> BookScreen(
                                onBack = { screen = Screen.HOME },
                                initialList = bookList,
                                onOpenHandwriting = { mode ->
                                    bookList = mode      // 记住从哪张字表进来的
                                    screen = Screen.HANDWRITE
                                }
                            )
                            Screen.SETTINGS -> SettingsScreen(onBack = { screen = Screen.HOME })
                            Screen.STUDY -> StudyScreen(onExit = {
                                screen = Screen.HOME
                                // 等转场走完再清会话，否则退出的那一屏会先闪一下结算页
                                scope.launch {
                                    delay(320)
                                    AppState.endSession()
                                }
                            })

                            Screen.HANDWRITE -> HandwritingScreen(
                                // 退出回到原来那张字表
                                onExit = { screen = Screen.BOOK }
                            )
                        }
                        }
                        }
                    }
                }
            }
        }
    }
}
