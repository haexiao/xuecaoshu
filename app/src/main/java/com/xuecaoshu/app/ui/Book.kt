package com.xuecaoshu.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xuecaoshu.app.AppState
import com.xuecaoshu.app.Feedback
import com.xuecaoshu.app.data.DayStat
import kotlin.math.ceil

enum class Metric { COUNT, TIME }
enum class ChartView { WEEK, MONTH }

@Composable
fun BookScreen(
    onBack: () -> Unit,
    initialList: String? = null,
    onOpenHandwriting: (String?) -> Unit = {}
) {
    var listMode by remember { mutableStateOf(initialList) }
    BackHandler {
        if (listMode != null) listMode = null else onBack()
    }
    AnimatedContent(
        targetState = listMode,
        transitionSpec = {
            // 进字表 = 前进（从右滑入）；回字库首页 = 后退（向右滑出）
            val back = targetState == null
            val dir = if (back) -1 else 1
            (fadeIn(tween(200)) + slideInHorizontally(tween(240)) { dir * it / 6 })
                .togetherWith(fadeOut(tween(140)) + slideOutHorizontally(tween(200)) { -dir * it / 8 })
        },
        label = "book"
    ) { mode ->
        if (mode != null) {
            CharListScreen(
                onlyStarred = mode == "star",
                onOpenHandwriting = { onOpenHandwriting(mode) }
            ) { listMode = null }
        } else {
            BookHome(onBack = onBack, onOpenList = { listMode = it })
        }
    }
}

// ------------------------------------------------------------------ 字库主页
@Composable
private fun BookHome(onBack: () -> Unit, onOpenList: (String) -> Unit) {
    val p = Ink.palette
    var metric by remember { mutableStateOf(Metric.COUNT) }
    var view by remember { mutableStateOf(ChartView.WEEK) }
    var selected by remember { mutableStateOf(-1) }
    // 换视图时清掉选中，避免下标越界
    LaunchedEffect(view) { selected = -1 }

    val total = AppState.charsOfLevel(AppState.settings.level).size
    val learned = AppState.learnedCount()
    val ratio = if (total == 0) 0f else learned.toFloat() / total
    val starred = AppState.starredChars().size
    val today = AppState.todayStat()
    val all = AppState.totalStat()

    val series = if (view == ChartView.WEEK) {
        AppState.daySeries(AppState.historyDays())
    } else {
        AppState.monthSeries12(AppState.historyMonths())
    }

    Column(
        Modifier.fillMaxSize().background(p.bg).padding(horizontal = 22.dp)
    ) {
        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "‹", color = p.ink2, fontSize = 26.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp))
                    .clickable { onBack() }.padding(horizontal = 8.dp)
            )
            Spacer(Modifier.size(4.dp))
            Text("字库", color = p.ink, fontSize = 20.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Text("$learned / $total", color = p.muted, fontSize = 11.sp)
        }

        Text(AppState.levelName, color = p.muted, fontSize = 10.sp)
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                .background(p.line)
        ) {
            Box(
                Modifier.fillMaxWidth(ratio.coerceIn(0f, 1f))
                    .height(6.dp).clip(RoundedCornerShape(3.dp))
                    .background(p.accent)
            )
        }

        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EntryRow("全部字库", "$total 字", Modifier.weight(1f)) { onOpenList("all") }
            EntryRow("我的收藏", "$starred 字", Modifier.weight(1f)) { onOpenList("star") }
        }

        Spacer(Modifier.height(14.dp))
        SectionLabel("学习统计")
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MiniStat("今日字数", "${today.learned}", "字", Modifier.weight(1f),
                second = "${today.reviewed}")
            MiniStat("累计字数", "${all.learned}", "字", Modifier.weight(1f),
                second = "${all.reviewed}")
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MiniStat("今日时长", "${ceil(today.seconds / 60.0).toInt()}", "分钟",
                Modifier.weight(1f))
            MiniStat("累计时长", "${ceil(all.seconds / 60.0).toInt()}", "分钟",
                Modifier.weight(1f))
        }

        Spacer(Modifier.height(16.dp))
        SectionLabel("趋势")
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Chip("字数", metric == Metric.COUNT) { metric = Metric.COUNT }
            Spacer(Modifier.size(6.dp))
            Chip("时间", metric == Metric.TIME) { metric = Metric.TIME }
            Spacer(Modifier.weight(1f))
            Chip("最近一周", view == ChartView.WEEK) { view = ChartView.WEEK }
            Spacer(Modifier.size(6.dp))
            Chip("按月查看", view == ChartView.MONTH) { view = ChartView.MONTH }
        }
        Spacer(Modifier.height(10.dp))
        TrendChart(
            series, metric, view, selected,
            modifier = Modifier.weight(1f)
        ) { selected = it }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SectionLabel(text: String) {
    val p = Ink.palette
    Text(text, color = p.muted, fontSize = 11.sp)
}

@Composable
private fun EntryRow(title: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    val p = Ink.palette
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(p.card)
            .clickable {
                Feedback.tap()
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Text("›", color = p.muted, fontSize = 14.sp)
        }
        Spacer(Modifier.height(4.dp))
        Text(value, color = p.accent, fontSize = 13.sp)
    }
}


@Composable
private fun MiniStat(
    label: String,
    value: String,
    unit: String,
    modifier: Modifier,
    /** 第二个数（复习量）；给 null 就只显示一个数 */
    second: String? = null
) {
    val p = Ink.palette
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(p.card)
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        Text(label, color = p.muted, fontSize = 9.sp)
        Spacer(Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, color = p.accent, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            if (second != null) {
                Text(" / ", color = p.muted, fontSize = 13.sp)
                Text(second, color = p.good, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.size(2.dp))
            Text(unit, color = p.muted, fontSize = 9.sp)
        }
    }
}

@Composable
private fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    val p = Ink.palette
    Box(
        Modifier.clip(RoundedCornerShape(14.dp))
            .background(if (on) p.accent else p.card)
            .clickable {
                Feedback.tap()
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Text(text, color = if (on) onColor(p.accent) else p.ink2, fontSize = 12.sp)
    }
}

/** 新学与复习堆叠成一根柱子，点一下看具体数值。 */
@Composable
private fun TrendChart(
    series: List<Pair<String, DayStat>>,
    metric: Metric,
    view: ChartView,
    selected: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit
) {
    val p = Ink.palette

    // 柱子等宽：一周视图用固定宽度（可横滑），月视图平分 12 格
    // 两种视图都用固定柱宽，超出屏幕就横滑
    val barW = 34.dp
    // 两种视图各自一份滚动状态，且初值给 Int.MAX_VALUE：
    // ScrollState 会在测量完成后自动把值夹到 maxValue，于是第一帧渲染就停在最右
    // （最近的一天）。若初值是 0，会先画最左边、下一帧再跳到最右，那一帧就是闪。
    val scroll = remember(view) { ScrollState(Int.MAX_VALUE) }

    val learnedVals = series.map { it.second.learned }
    val reviewVals = series.map { it.second.reviewed }
    val timeVals = series.map { it.second.seconds }

    val maxTotal = if (metric == Metric.COUNT) {
        series.maxOfOrNull { it.second.learned + it.second.reviewed } ?: 0
    } else {
        timeVals.maxOrNull() ?: 0
    }.coerceAtLeast(1)

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val areaH = maxHeight - 44.dp          // 上面一行数字 + 下面一行日期
        Row(
            Modifier
                .fillMaxSize()
                .horizontalScroll(scroll),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            series.forEachIndexed { i, (key, _) ->
                val on = i == selected
                val a = learnedVals[i]
                val b = reviewVals[i]
                val total = if (metric == Metric.COUNT) a + b else timeVals[i]
                val label = if (view == ChartView.WEEK) key.takeLast(5) else key.takeLast(2)
                val tip = if (metric == Metric.COUNT) "$total"
                else "${ceil(timeVals[i] / 60.0).toInt()}"

                Column(
                    Modifier
                        .width(barW)
                        .fillMaxHeight()
                        .pointerInput(i) {
                            detectTapGestures { onSelect(if (selected == i) -1 else i) }
                        }
                ) {
                    // 选中的柱子：数字写在柱子上面
                    Text(
                        if (on) tip else "",
                        color = if (metric == Metric.COUNT) p.ink else p.ink,
                        fontSize = 9.sp,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth().height(16.dp),
                        textAlign = TextAlign.Center
                    )

                    Box(
                        Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        if (total == 0) {
                            Box(
                                Modifier.fillMaxWidth(0.7f).height(2.dp)
                                    .clip(RoundedCornerShape(1.dp))
                                    .background(p.line)
                            )
                        } else if (metric == Metric.COUNT) {
                            Column(
                                Modifier.fillMaxWidth(0.72f),
                                verticalArrangement = Arrangement.Bottom
                            ) {
                                if (b > 0) Box(
                                    Modifier.fillMaxWidth()
                                        .height(areaH * (b.toFloat() / maxTotal))
                                        .clip(
                                            RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)
                                        )
                                        .background(if (on) p.good else p.good.copy(alpha = 0.6f))
                                )
                                if (a > 0) Box(
                                    Modifier.fillMaxWidth()
                                        .height(areaH * (a.toFloat() / maxTotal))
                                        .clip(
                                            if (b > 0) RoundedCornerShape(0.dp)
                                            else RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)
                                        )
                                        .background(if (on) p.accent else p.accent.copy(alpha = 0.6f))
                                )
                            }
                        } else {
                            Box(
                                Modifier.fillMaxWidth(0.72f)
                                    .height(
                                        (areaH * (total.toFloat() / maxTotal))
                                            .coerceAtLeast(3.dp)
                                    )
                                    .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                    .background(
                                        if (on) p.ink else p.ink.copy(alpha = 0.45f)
                                    )
                            )
                        }
                    }

                    Text(
                        label,
                        color = if (on) p.accent else p.muted,
                        fontSize = 8.sp,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth().height(16.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}


/** 周显示星期，月显示日期，年显示月份。 */

// ------------------------------------------------------------------ 字表
/** 列表里每一格需要的东西，全部提前算好，滚动时不再查 map。 */


/** 右侧拖动条：按住拖可以把 3755 个字快速拉到任意位置。 */
