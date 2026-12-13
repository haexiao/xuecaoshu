package com.xuecaoshu.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.launch

/**
 * 给任意页面挂「下拉出查字面板」。
 *
 * 用法：把页面内容整个塞进来，手指在内容上往下拖就拉出查字面板，
 * 上拖或按返回关掉。手势只监听垂直拖动，子内容的点击不受影响。
 *
 * 首页和学习页共用这一份，别再各写一套。
 */
@Composable
fun PullDownSearchHost(content: @Composable (searchOpen: Boolean) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val fullH = constraints.maxHeight.toFloat()
        val scope = rememberCoroutineScope()

        var panelOpen by remember { mutableStateOf(false) }
        var settledOpen by remember { mutableStateOf(false) }
        var off by remember { mutableFloatStateOf(-1f) }

        remember(fullH) { if (off == -1f) off = -fullH; Unit }

        val settleTo: (Float) -> Unit = { target ->
            scope.launch {
                androidx.compose.animation.core.animate(
                    initialValue = off,
                    targetValue = target,
                    animationSpec = androidx.compose.animation.core.tween(200)
                ) { v, _ -> off = v }
                if (target >= -1f) {
                    settledOpen = true
                } else {
                    panelOpen = false
                    settledOpen = false
                }
            }
        }

        BackHandler(enabled = panelOpen) { settleTo(-fullH) }

        val onDrag: (Float) -> Unit = { d ->
            if (!panelOpen) {
                if (d > 0f) {
                    panelOpen = true
                    off = (-fullH + d).coerceIn(-fullH, 0f)
                }
            } else {
                off = (off + d).coerceIn(-fullH, 0f)
            }
        }
        val onDragEnd: (Float) -> Unit = { v ->
            val open = if (kotlin.math.abs(v) > 800f) v > 0f else off > -fullH * 0.5f
            settleTo(if (open) 0f else -fullH)
        }

        Box(
            Modifier
                .fillMaxSize()
                .draggable(
                    orientation = Orientation.Vertical,
                    state = rememberDraggableState { onDrag(it) },
                    onDragStopped = { onDragEnd(it) }
                )
        ) {
            content(panelOpen)
        }

        if (panelOpen) {
            val reveal = (fullH + off).coerceIn(0f, fullH)
            val revealDp = with(LocalDensity.current) { reveal.toDp() }
            Box(Modifier.fillMaxSize().clipToBounds()) {
                Box(Modifier.fillMaxWidth().height(revealDp).clipToBounds()) {
                    SearchPanel(
                        active = settledOpen,
                        onClose = { settleTo(-fullH) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(with(LocalDensity.current) { fullH.toDp() })
                            .draggable(
                                orientation = Orientation.Vertical,
                                state = rememberDraggableState { onDrag(it) },
                                onDragStopped = { onDragEnd(it) }
                            )
                    )
                }
            }
        }
    }
}
