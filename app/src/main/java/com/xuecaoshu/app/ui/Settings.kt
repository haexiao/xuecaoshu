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

private val HELP_TEXT = """
学草书把认字拆成一张一张卡片，和背单词的节奏一样。

· 学习 / 复习
主页两个入口：学习是还没学会的字，复习是到期该巩固的字。一屏一个字，四选一。
如果还有到期的字没复习，点「学习」会先提醒一句，可以选「马上复习」或「仍然学习」。

· 三个操作
看答案 —— 不选直接看答案，算一次答错。
熟 —— 你已经会了，直接标熟：算毕业，以后不再进复习（想重新学可以在字库里「重学」）。
收藏 —— 记不住的字收进来，之后在我的收藏里单独练。

答完自动展开解析：草书、楷书，加上每个繁体的繁草与繁体（一简多繁的字如「干」，
会同时列出 乾 和 幹）。字没有繁体就不展开解析，只看选项变色。
答完之后点任意一个选项，那一格的字会在草书和楷书之间切换，再点切回。

· 四个选项是怎么来的
正确答案之外的三项取自形近字表：按字形相似度聚类得出，楷书和草书各一套，
用哪套在「我的 → 干扰项相似度」里选。其中还包含《草诀百韵歌》里点名的
相似字（如 郊/郭、矛/柔、孤/殆）。每次从候选里随机挑三个，位置也会打乱。

· 怎样才算学会
同一个字连对 3 次，顶部三条连击指示全亮就学会。中途答错一次，连击清零，从头再来。
换草书字体只影响显示，连击和复习进度是同一份。

· 复习间隔
学会后按难度因子 ef 滚动：答对间隔变长，答错回到 1 天。
ef 由字频决定起点（常用字 2.70，罕用字 2.00），答对 +0.10，答错 −0.20。
间隔超过 100 天就毕业，不再自动出现。

· 到期没复习会怎样
不会扣分、不会降级、也不会跳过，它就排在复习队列的最前面等你。
但每次复习只处理「复习每组」那么多字，如果每天到期的比这多，
欠账会越积越多，所以尽量别停。

· 复习分组
分组只在你点进复习的那一刻成立，按当时到期的字从早到晚取一组。
中途退出的话，已经复习过的字进度已经记下、到期时间往后挪了；
没复习的字仍然到期，下次进复习会重新成组。

· 字库页
可以按 全部 / 未学习 / 复习中 / 复习完成 / 已标熟 筛选，左右滑动可以直接切换这几档；
也能按字频顺序、字库顺序或乱序排序，右侧有快速滚动条。
单击一个字切换草书 / 楷书，长按进入多选，能批量标熟、重学、收藏。

· 每组多少字
新学每组：一次学习取多少个新字（不是每天的上限，学完可以再开一组）。
复习每组：一次复习最多看多少个到期字。

· 学习顺序
字频顺序：先学最常用的字（默认）。
字库顺序：按 GB2312 编码顺序。
全部乱序：随机抽。

· 字库来源
在「我的 → 字库」里可以选 GB2312 一级 / 二级 / 一级+二级，
也可以选「我的收藏」——这时学习、复习、统计都只算你收藏的字，等于拿收藏当教材。
换字库会结束当前没学完的那一轮，避免两边混在一起。

· 趋势
字库页底部有两个视图：最近一周（横轴 月-日，最少 30 天，可左右滑动看更早）
和按月查看（横轴 01…12，可滑动看更早的月份）。点某根柱子，柱子上方会显示当天的数值。

· 搜索
在任意页面往下拉（首页、学习、复习都行），会盖下一层搜索面板：输入汉字，每个字一行显示 楷书 / 繁体 / 草书 / 草书繁体。上滑或返回关闭。
面板上方三个按钮只切换这一页的草书字体，不影响全局设置。上滑或返回键收起。

· 一言
联网时取自 hitokoto.cn 的诗词分类，并缓存上一条；只收中文句子，带假名或外文的会跳过。
断网时用缓存或内置的 48 句古诗。点句子切换草书 / 楷书，点「换一句」换一条。
楷书按「我的 → 常规字体」显示。字号在「我的 → 一言字号」里调，
字数多时按标点自动分列，不会缩小字号。

· 手写练习
入口在「字库 → 全部字库」列表底部。底图垫画布的 86%，画笔宽 3.33%，
笔宽 / 字形 = 3.87%，和 PC 端训练集同一比例。
一个字可以存多张，缩略图条切换；重写清空全部笔迹，撤回只删最后一笔。
保存后是 128×128 的灰度图，「我的 → 数据 → 导出手写练习」可以打包传到电脑。

· 干扰项相似度
在「我的 → 学习」里选。楷书字体：干扰项取自楷书形近字表；
行云草书：取自草书形近字表。两套表按各自字形算的，候选几乎不重合。
改完立刻生效，不影响学习进度。
""".trimIndent()

private val ABOUT_TEXT = """
学草书 v${BuildConfig.VERSION_NAME}　·　单机应用，无账号，无广告。
本项目以 GNU General Public License v3.0 开源，源码见 github.com/haexiao/xuecaoshu。

· 数据来源
字库：GB2312 编码空间（6763 字，一级 3755 / 二级 3008）。
形近字：字形相似度聚类，楷书 / 草书两套独立表，各 6763 字；
　　　　另并入《草诀百韵歌》释义里点名的相似字 27 组。
繁简对照：Unicode Unihan 的 kTraditionalVariant，并用 OpenCC 补漏，
　　　　共 2448 行、93 组一简多繁。
字频：Jun Da 现代汉语字频表（6763 字中 6696 字有排名，其余多为偏旁部件）。
一言：hitokoto.cn。

· 字体
行云草书 —— 随附授权书，见原字体包（不随源码分发）。
钟齐流江毛笔草体 —— 钟齐字库，免费字体。
草檀斋毛体 —— 草檀斋，免费字体。
霞鹜文楷 —— lxgw/LxgwWenKai，SIL Open Font License 1.1。
思源黑体 —— notofonts/noto-cjk，SIL Open Font License 1.1。
思源宋体 —— adobe-fonts/source-han-serif，SIL Open Font License 1.1。

· 更新
「我的 → 关于」最下面有「检查更新」，右边显示当前版本号。点一下会去 GitHub 查最新版，
有新版本时右边会出现「更新到最新版本 vX.Y」，再点一下直接在应用内下载并安装。
国内网络下 GitHub 接口和下载常被阻断，会自动换几个镜像地址重试。

· 存储
进度存在应用私有目录的 progress.json，每天自动备份一份 progress.bak.json。
手写样本存在 filesDir/handwriting/（img 放 PNG，index.jsonl 一行一张），
在「数据 → 导出手写练习」里打包成 zip。
主文件丢失、过短或解析不出来时，下次启动会用备份恢复。
可在「数据」里导出 / 导入。卸载应用会一并删除，换机前记得先导出。
出现过闪退的话，「数据」里会多一项「崩溃日志」，可以复制出来反馈。
""".trimIndent()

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
