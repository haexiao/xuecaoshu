package com.xuecaoshu.app.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import com.xuecaoshu.app.data.UpdateCheck
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.xuecaoshu.app.AppState
import com.xuecaoshu.app.CrashLog
import com.xuecaoshu.app.BuildConfig
import com.xuecaoshu.app.Feedback
import com.xuecaoshu.app.data.CursiveFace
import com.xuecaoshu.app.data.LearnOrder
import com.xuecaoshu.app.data.SimilarFace
import com.xuecaoshu.app.data.RegularFont
import kotlin.math.roundToInt
import java.io.File

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val p = Ink.palette
    BackHandler { onBack() }
    val ctx = LocalContext.current
    val s = AppState.settings
    var showClear by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var showCrash by remember { mutableStateOf(false) }

    val importer = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()?.let { AppState.importArchive(it) }
        }
    }

    Column(Modifier.fillMaxSize().background(p.bg)) {
        Row(
            Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "‹", color = p.ink2, fontSize = 26.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp))
                    .clickable { onBack() }.padding(horizontal = 8.dp, vertical = 2.dp)
            )
            Spacer(Modifier.padding(horizontal = 3.dp))
            Text("我的", color = p.ink, fontSize = 20.sp, fontWeight = FontWeight.Medium)
        }

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
        ) {
            Spacer(Modifier.height(2.dp))

            GroupTitle("学习")
            Group {
                DropdownRow(
                    "字库",
                    AppState.levelName,
                    listOf("GB2312 一级", "GB2312 二级", "GB2312 一级 + 二级", "我的收藏")
                ) { i ->
                    AppState.updateSettings {
                        if (i == 3) it.copy(starredBook = true)
                        else it.copy(
                            starredBook = false,
                            level = when (i) { 0 -> 1; 1 -> 2; else -> 0 }
                        )
                    }
                }
                Divider()
                DropdownRow(
                    "新学每组", "${s.dailyNew} 字 / 组",
                    listOf("5 字 / 组", "10 字 / 组", "15 字 / 组", "20 字 / 组")
                ) { i -> AppState.updateSettings { it.copy(dailyNew = listOf(5, 10, 15, 20)[i]) } }
                Divider()
                DropdownRow(
                    "复习每组", "${s.dailyReview} 字 / 组",
                    listOf("5 字 / 组", "10 字 / 组", "15 字 / 组", "20 字 / 组")
                ) { i -> AppState.updateSettings { it.copy(dailyReview = listOf(5, 10, 15, 20)[i]) } }
                Divider()
                DropdownRow(
                    "学习顺序",
                    when (s.order) {
                        LearnOrder.FREQ -> "字频顺序"
                        LearnOrder.BOOK -> "字库顺序"
                        else -> "全部乱序"
                    },
                    listOf("字频顺序", "字库顺序", "全部乱序")
                ) { i ->
                    AppState.updateSettings {
                        it.copy(
                            order = when (i) {
                                0 -> LearnOrder.FREQ
                                1 -> LearnOrder.BOOK
                                else -> LearnOrder.RANDOM
                            }
                        )
                    }
                }
                Divider()
                DropdownRow(
                    "干扰项相似度",
                    if (s.similarFace == SimilarFace.CAO) "行云草书" else "楷书字体",
                    listOf("楷书字体", "行云草书")
                ) { i ->
                    AppState.updateSettings {
                        it.copy(similarFace = if (i == 1) SimilarFace.CAO else SimilarFace.KAI)
                    }
                }
            }

            GroupTitle("显示与字体")
            Group {
                SwitchRow("深色模式", s.darkTheme) { v ->
                    AppState.updateSettings { it.copy(darkTheme = v) }
                }
                Divider()
                RangeRow("一言字号", s.quoteSize, 28, 80, "sp") { v ->
                    AppState.updateSettings { it.copy(quoteSize = v) }
                }
                Divider()
                DropdownRow(
                    "草书字体",
                    when (s.cursiveFace) {
                        CursiveFace.XINGYUN -> "行云草书"
                        CursiveFace.ZHONGQI -> "钟齐流江"
                        else -> "草檀斋毛体"
                    },
                    listOf("行云草书", "钟齐流江", "草檀斋毛体")
                ) { i ->
                    AppState.updateSettings {
                        it.copy(
                            cursiveFace = when (i) {
                                0 -> CursiveFace.XINGYUN
                                1 -> CursiveFace.ZHONGQI
                                else -> CursiveFace.MAOTI
                            }
                        )
                    }
                }
                Divider()
                DropdownRow(
                    "常规字体",
                    when (s.regularFont) {
                        RegularFont.SYSTEM -> "系统字体"
                        RegularFont.WENKAI -> "霞鹜文楷"
                        RegularFont.SERIF -> "思源宋体"
                        else -> "思源黑体"
                    },
                    listOf("系统字体", "霞鹜文楷", "思源黑体", "思源宋体")
                ) { i ->
                    AppState.updateSettings {
                        it.copy(
                            regularFont = when (i) {
                                0 -> RegularFont.SYSTEM
                                1 -> RegularFont.WENKAI
                                2 -> RegularFont.NOTO
                                else -> RegularFont.SERIF
                            }
                        )
                    }
                }

            }

            GroupTitle("声音与触感")
            Group {
                SliderRow("点击音效", s.soundLevel) { v ->
                    AppState.updateSettings { it.copy(soundLevel = v) }
                }
                Divider()
                SliderRow("点击震动", s.vibrateLevel) { v ->
                    AppState.updateSettings { it.copy(vibrateLevel = v) }
                }
            }

            GroupTitle("数据")
            Group {
                ArrowRow("进度导出", "发送存档文件") {
                    runCatching {
                        AppState.persist()
                        val f = File(ctx.filesDir, "progress.json")
                        val uri = FileProvider.getUriForFile(
                            ctx, "${ctx.packageName}.fileprovider", f
                        )
                        val i = Intent(Intent.ACTION_SEND).apply {
                            type = "application/json"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        ctx.startActivity(Intent.createChooser(i, "导出学习进度"))
                    }
                }
                Divider()
                ArrowRow("导出手写练习", "打包 zip 传到电脑") {
                    runCatching {
                        val zip = com.xuecaoshu.app.data.HwStore.exportZip(ctx)
                        val uri = FileProvider.getUriForFile(
                            ctx, "${ctx.packageName}.fileprovider", zip
                        )
                        val i = Intent(Intent.ACTION_SEND).apply {
                            type = "application/zip"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        ctx.startActivity(Intent.createChooser(i, "导出手写练习"))
                    }
                }
                Divider()
                ArrowRow("进度导入", "从存档文件恢复") {
                    importer.launch(arrayOf("application/json", "text/plain", "*/*"))
                }
                Divider()
                ArrowRow("清除学习进度", "清空全部记录") { showClear = true }
                if (CrashLog.exists(ctx)) {
                    Divider()
                    ArrowRow("崩溃日志", "上次异常退出记录") { showCrash = true }
                }
            }

            GroupTitle("关于")
            Group {
                ArrowRow("说明", "怎么看怎么用") { showHelp = true }
                Divider()
                ArrowRow("关于本应用", "版本与数据来源") { showAbout = true }
                Divider()
                CheckUpdateRow(currentVersion = BuildConfig.VERSION_NAME)
            }

            Spacer(Modifier.height(28.dp))
        }
    }

    if (showClear) {
        AlertDialog(
            onDismissRequest = { showClear = false },
            title = { Text("清除学习进度", color = p.ink) },
            text = {
                Text(
                    "会清空全部已学记录、收藏和统计，设置保留。此操作不可撤销。",
                    color = p.ink2
                )
            },
            confirmButton = {
                Text(
                    "清除",
                    color = p.accent,
                    fontSize = 15.sp,
                    modifier = Modifier.clickable {
                        Feedback.tap()
                        AppState.clearProgress()
                        showClear = false
                    }.padding(8.dp)
                )
            },
            dismissButton = {
                Text(
                    "取消",
                    color = p.muted,
                    fontSize = 15.sp,
                    modifier = Modifier.clickable { showClear = false }.padding(8.dp)
                )
            },
            containerColor = p.card
        )
    }

    if (showCrash) InfoDialog("崩溃日志", CrashLog.read(ctx)) { showCrash = false }
    if (showHelp) InfoDialog("说明", HELP_TEXT) { showHelp = false }
    if (showAbout) InfoDialog("关于", ABOUT_TEXT) { showAbout = false }
}



/**
 * 用系统安装器打开下载好的 APK。
 * Android 7+ 必须通过 FileProvider 给 content:// 地址，file:// 会被 FileUriExposedException 拦掉。
 */
private fun installApk(ctx: android.content.Context, apk: java.io.File) {
    runCatching {
        val uri = androidx.core.content.FileProvider.getUriForFile(
            ctx, ctx.packageName + ".fileprovider", apk
        )
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(intent)
    }
}

/**
 * 「检查更新」一行，样式与上面的 ArrowRow 一致：左标题、右状态、有新版才带箭头。
 * 状态直接写在右侧，不再另起一行说明。
 */
@Composable
private fun CheckUpdateRow(currentVersion: String) {
    val p = Ink.palette
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<UpdateCheck.Result?>(null) }
    var downloading by remember { mutableStateOf(-1) }   // -1 = 未在下载
    var downloadFailed by remember { mutableStateOf(false) }

    val r = result
    val hasNew = r != null && r.ok && r.latest != null &&
        UpdateCheck.isNewer(r.latest, currentVersion)

    val rightText = when {
        downloading >= 0 -> "下载中 $downloading%"
        downloadFailed -> "下载失败，点此重试"
        checking -> "检查中……"
        r == null -> "v$currentVersion"
        hasNew -> "更新到最新版本 v${r.latest}"
        r.ok -> "已是最新版本 v$currentVersion"
        // 带上具体原因（超时 / HTTP 403 / 域名解析失败…），用户能判断是网络问题还是别的
        else -> "检查失败：${r.error ?: "未知"}，点此重试"
    }

    Row(
        Modifier.fillMaxWidth().height(58.dp)
            .clickable {
                if (checking) return@clickable
                Feedback.tap()
                downloadFailed = false
                if (hasNew) {
                    // 有新版：应用内下载 APK 再拉安装器；没有 APK 资产才退回浏览器
                    val apk = r?.apkUrl
                    if (apk.isNullOrEmpty()) {
                        runCatching {
                            ctx.startActivity(
                                android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse(r?.url ?: "https://github.com/haexiao/xuecaoshu/releases")
                                )
                            )
                        }
                    } else {
                        scope.launch {
                            checking = true
                            downloading = 0
                            val dir = java.io.File(ctx.cacheDir, "update")
                            val dest = java.io.File(dir, "xuecaoshu-${r.latest}.apk")
                            val file = UpdateCheck.downloadApk(apk, dest) { pct -> downloading = pct }
                            checking = false
                            downloading = -1
                            if (file != null) {
                                installApk(ctx, file)
                            } else {
                                downloadFailed = true
                            }
                        }
                    }
                } else {
                    result = null
                    checking = true
                    scope.launch {
                        result = UpdateCheck.check()
                        checking = false
                    }
                }
            }
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("检查更新", color = p.ink, fontSize = 14.sp)
        Spacer(Modifier.weight(1f))
        Text(
            rightText,
            color = if (hasNew) p.accent else p.muted,
            fontSize = 13.sp
        )
        if (hasNew) {
            Spacer(Modifier.padding(horizontal = 3.dp))
            Text("›", color = p.muted, fontSize = 15.sp)
        }
    }
}

@Composable
private fun GroupTitle(text: String) {
    val p = Ink.palette
    Text(
        text,
        color = p.muted,
        fontSize = 11.sp,
        modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 8.dp)
    )
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    val p = Ink.palette
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.card)
    ) { content() }
}

@Composable
private fun Divider() {
    val p = Ink.palette
    Box(
        Modifier.fillMaxWidth().padding(start = 18.dp).height(1.dp)
            .background(p.line.copy(alpha = 0.55f))
    )
}

@Composable
private fun SwitchRow(title: String, value: Boolean, onChange: (Boolean) -> Unit) {
    val p = Ink.palette
    Row(
        Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = p.ink, fontSize = 14.sp)
        Spacer(Modifier.weight(1f))
        Switch(
            checked = value,
            onCheckedChange = { v ->
                Feedback.tap()
                onChange(v)
            },
            colors = SwitchDefaults.colors(
                checkedThumbColor = p.bg,
                checkedTrackColor = p.good,
                uncheckedThumbColor = p.muted,
                uncheckedTrackColor = p.line
            )
        )
    }
}

@Composable
private fun SliderRow(title: String, level: Int, onChange: (Int) -> Unit) {
    val p = Ink.palette
    Row(
        Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = p.ink, fontSize = 14.sp)
        Spacer(Modifier.width(10.dp))
        LevelSlider(
            level = level,
            onChange = onChange,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            if (level == 0) "关" else "$level%",
            color = if (level == 0) p.muted else p.ink2,
            fontSize = 12.sp,
            textAlign = TextAlign.End,
            modifier = Modifier.width(40.dp)
        )
    }
}

/** 自绘滑条：拖到 0 就是关闭。 */
@Composable
private fun LevelSlider(
    level: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = Ink.palette

    Box(
        modifier
            .height(30.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onChange(((offset.x / size.width) * 100f).roundToInt().coerceIn(0, 100))
                    Feedback.tap()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    onChange(
                        ((change.position.x / size.width) * 100f)
                            .roundToInt().coerceIn(0, 100)
                    )
                }
            }
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = maxWidth
            val frac = level / 100f

            Box(
                Modifier.align(Alignment.CenterStart)
                    .fillMaxWidth().height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(p.line)
            )
            Box(
                Modifier.align(Alignment.CenterStart)
                    .fillMaxWidth(frac)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (level == 0) p.line else p.accent)
            )
            Box(
                Modifier.align(Alignment.CenterStart)
                    .offset(x = (w * frac - 9.dp).coerceAtLeast((-9).dp))
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(if (level == 0) p.muted else p.accent)
            )
        }
    }
}

/** 带上下限的滑条，拖到哪一格就是多少。 */
@Composable
private fun RangeRow(
    title: String,
    value: Int,
    min: Int,
    max: Int,
    suffix: String,
    onChange: (Int) -> Unit
) {
    val p = Ink.palette
    Box(
        Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 18.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = p.ink, fontSize = 14.sp)
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier.weight(1f).height(30.dp)
                    .pointerInput(min, max) {
                        fun pick(x: Float): Int {
                            val f = (x / size.width).coerceIn(0f, 1f)
                            return (min + f * (max - min)).roundToInt().coerceIn(min, max)
                        }
                        detectTapGestures { off ->
                            onChange(pick(off.x))
                            Feedback.tap()
                        }
                    }
                    .pointerInput(min, max) {
                        fun pick(x: Float): Int {
                            val f = (x / size.width).coerceIn(0f, 1f)
                            return (min + f * (max - min)).roundToInt().coerceIn(min, max)
                        }
                        detectHorizontalDragGestures { ch, _ -> onChange(pick(ch.position.x)) }
                    }
            ) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val w = maxWidth
                    val frac = (value - min).toFloat() / (max - min)
                    Box(
                        Modifier.align(Alignment.CenterStart).fillMaxWidth().height(6.dp)
                            .clip(RoundedCornerShape(3.dp)).background(p.line)
                    )
                    Box(
                        Modifier.align(Alignment.CenterStart).fillMaxWidth(frac).height(6.dp)
                            .clip(RoundedCornerShape(3.dp)).background(p.accent)
                    )
                    Box(
                        Modifier.align(Alignment.CenterStart)
                            .offset(x = (w * frac - 9.dp).coerceAtLeast((-9).dp))
                            .size(18.dp).clip(CircleShape).background(p.accent)
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                "$value$suffix", color = p.ink2, fontSize = 12.sp,
                textAlign = TextAlign.End, modifier = Modifier.width(44.dp)
            )
        }
    }
}

@Composable
private fun DropdownRow(
    title: String,
    value: String,
    options: List<String>,
    onPick: (Int) -> Unit
) {
    val p = Ink.palette
    var expanded by remember { mutableStateOf(false) }
    val menuWidth = 168.dp
    BoxWithConstraints {
        val rowWidth = maxWidth
        Row(
            Modifier.fillMaxWidth().height(58.dp)
                .clickable {
                    Feedback.tap()
                    expanded = true
                }.padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, color = p.ink, fontSize = 14.sp)
            Spacer(Modifier.weight(1f))
            Text(value, color = p.muted, fontSize = 13.sp)
            Spacer(Modifier.padding(horizontal = 3.dp))
            Text("▾", color = p.muted, fontSize = 10.sp)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            offset = DpOffset(x = (rowWidth - menuWidth).coerceAtLeast(0.dp), y = 0.dp),
            modifier = Modifier.width(menuWidth)
        ) {
            options.forEachIndexed { i, opt ->
                DropdownMenuItem(
                    modifier = Modifier.width(menuWidth),
                    text = {
                        Text(
                            opt,
                            color = if (opt == value) p.accent else p.ink,
                            fontSize = 14.sp,
                            fontWeight = if (opt == value) FontWeight.SemiBold
                            else FontWeight.Normal
                        )
                    },
                    onClick = {
                        Feedback.tap()
                        onPick(i)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun ArrowRow(title: String, value: String, onClick: () -> Unit) {
    val p = Ink.palette
    Row(
        Modifier.fillMaxWidth().height(58.dp)
            .clickable {
                Feedback.tap()
                onClick()
            }.padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = p.ink, fontSize = 14.sp)
        Spacer(Modifier.weight(1f))
        Text(value, color = p.muted, fontSize = 13.sp)
        Spacer(Modifier.padding(horizontal = 3.dp))
        Text("›", color = p.muted, fontSize = 15.sp)
    }
}

@Composable
private fun InfoDialog(title: String, body: String, onClose: () -> Unit) {
    val p = Ink.palette
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title, color = p.ink) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(body, color = p.ink2, fontSize = 13.sp, lineHeight = 20.sp)
            }
        },
        confirmButton = {
            Text(
                "知道了",
                color = p.accent,
                fontSize = 15.sp,
                modifier = Modifier.clickable { onClose() }.padding(8.dp)
            )
        },
        containerColor = p.card
    )
}
