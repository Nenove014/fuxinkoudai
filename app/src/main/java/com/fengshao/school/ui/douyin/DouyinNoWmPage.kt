package com.fengshao.school.ui.douyin

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import com.fengshao.school.ui.glass.LiquidButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import com.fengshao.school.ui.glass.LiquidOutlinedButton
import com.fengshao.school.ui.glass.whiteGlassCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.fengshao.school.R
import com.fengshao.school.data.douyin.DouyinNoWm
import com.fengshao.school.i18n.I18n
import com.fengshao.school.i18n.Text
import com.fengshao.school.ui.schedule.DrawerPageHeader
import com.fengshao.school.ui.schedule.MenuButton
import com.fengshao.school.ui.theme.GlassEdge
import com.fengshao.school.ui.theme.InkDark
import com.fengshao.school.ui.theme.InkMid
import com.fengshao.school.ui.theme.InkGray
import com.fengshao.school.ui.theme.IsDark
import com.fengshao.school.ui.theme.appBackground
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val DouyinRed = Color(0xFFFE2C55)
private val DouyinRedSoft = Color(0xFFFFECF0)

/**
 * 课程右侧抽屉 · 第五栏：抖音无水印。
 * 粘贴公开分享链接 → 解析图片 / 视频 → 预览并保存到相册。
 */
@Composable
fun DouyinNoWmPage(
    modifier: Modifier = Modifier,
    headerModifier: Modifier = Modifier,
    onMenuClick: () -> Unit = {},
    onBack: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var link by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var savingKey by remember { mutableStateOf<String?>(null) }
    var savingAll by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var parsed by remember { mutableStateOf<DouyinNoWm.Parsed?>(null) }

    fun setMsg(text: String, error: Boolean = false) {
        message = text
        isError = error
    }

    fun itemKey(item: DouyinNoWm.MediaItem): String =
        "${item.kind.name}:${item.index}:${item.url}"

    fun doSave(target: DouyinNoWm.Parsed, list: List<DouyinNoWm.MediaItem>, all: Boolean) {
        if (list.isEmpty()) return
        com.fengshao.school.data.log.AppLog.event("Douyin", "save_start", "count" to list.size, "all" to all)
        scope.launch {
            if (all) savingAll = true else savingKey = itemKey(list.first())
            var ok = 0
            var fail = 0
            withContext(Dispatchers.IO) {
                list.forEach { item ->
                    val saved = runCatching {
                        DouyinNoWm.saveItemToGallery(context, item, target.author, target.desc)
                    }.getOrDefault(false)
                    if (saved) ok++ else fail++
                }
            }
            if (all) savingAll = false else savingKey = null
            com.fengshao.school.data.log.AppLog.event("Douyin", "save_done", "ok" to ok, "fail" to fail)
            if (fail == 0) {
                setMsg(
                    I18n.tri(
                        "已保存 $ok 项到相册（图片 Pictures/福信口袋，视频 Movies/福信口袋）",
                        "Saved $ok item(s) to gallery (images in Pictures/福信口袋, videos in Movies/福信口袋)",
                        "บันทึก $ok รายการลงอัลบั้มแล้ว (ภาพอยู่ Pictures/福信口袋 วิดีโออยู่ Movies/福信口袋)",
                    )
                )
                Toast.makeText(context, "已保存 $ok 项到相册", Toast.LENGTH_SHORT).show()
            } else {
                setMsg(
                    I18n.tri(
                        "已保存 $ok 项，$fail 项失败（可能是链接过期或网络中断）",
                        "Saved $ok, failed $fail (expired link or network issue)",
                        "บันทึก $ok รายการ ล้มเหลว $fail รายการ",
                    ),
                    error = ok == 0,
                )
            }
        }
    }

    var pendingSave by remember { mutableStateOf<Pair<List<DouyinNoWm.MediaItem>, Boolean>?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pending = pendingSave
        pendingSave = null
        val target = parsed
        if (granted && pending != null && target != null) {
            doSave(target, pending.first, pending.second)
        } else if (!granted) {
            setMsg(
                I18n.tri(
                    "需要存储权限才能保存到相册",
                    "Storage permission is required to save to gallery",
                    "ต้องอนุญาตที่เก็บข้อมูลเพื่อบันทึกลงอัลบั้ม",
                ),
                error = true,
            )
        }
    }

    fun requestSave(list: List<DouyinNoWm.MediaItem>, all: Boolean) {
        if (list.isEmpty()) return
        val needPerm = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        if (needPerm) {
            pendingSave = list to all
            permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            parsed?.let { doSave(it, list, all) }
        }
    }

    fun startParse() {
        val extracted = DouyinNoWm.extractLink(link)
        if (extracted == null) {
            setMsg(
                I18n.tri(
                    "没识别到抖音分享链接，请粘贴形如 https://v.douyin.com/xxxx 的链接",
                    "No Douyin share link found. Paste a link like https://v.douyin.com/xxxx",
                    "ไม่พบลิงก์แชร์ Douyin กรุณาวางลิงก์รูปแบบ https://v.douyin.com/xxxx",
                ),
                error = true,
            )
            return
        }
        busy = true
        message = null
        parsed = null
        com.fengshao.school.data.log.AppLog.event("Douyin", "parse_start")
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { DouyinNoWm.resolve(extracted) }
            }
            busy = false
            result.onSuccess { p ->
                com.fengshao.school.data.log.AppLog.event("Douyin", "parse_ok", "items" to p.items.size)
                parsed = p
                val videos = p.items.count { it.kind != DouyinNoWm.MediaKind.IMAGE }
                val images = p.items.count { it.kind == DouyinNoWm.MediaKind.IMAGE }
                val summary = when {
                    images == 0 -> I18n.tri(
                        "解析成功：视频 ${p.items.size} 个",
                        "Parsed ${p.items.size} video(s)",
                        "แยกข้อมูลสำเร็จ: วิดีโอ ${p.items.size} คลิป",
                    )
                    videos == 0 -> I18n.tri(
                        "解析成功：图片 ${p.items.size} 张",
                        "Parsed ${p.items.size} image(s)",
                        "แยกข้อมูลสำเร็จ: ภาพ ${p.items.size} ภาพ",
                    )
                    else -> I18n.tri(
                        "解析成功：视频 $videos 个 · 图片 $images 张",
                        "Parsed $videos video(s) · $images image(s)",
                        "แยกข้อมูลสำเร็จ: วิดีโอ $videos คลิป · ภาพ $images ภาพ",
                    )
                }
                setMsg(summary)
            }.onFailure { e ->
                com.fengshao.school.data.log.AppLog.w("Douyin", "parse_fail ${e.javaClass.simpleName}: ${e.message}")
                setMsg(
                    I18n.tri(
                        "解析失败：${e.message ?: "网络错误"}",
                        "Parse failed: ${e.message ?: "network error"}",
                        "แยกข้อมูลไม่สำเร็จ: ${e.message ?: "เครือข่ายผิดพลาด"}",
                    ),
                    error = true,
                )
            }
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .background(appBackground())
            .statusBarsPadding()
    ) {
        DrawerPageHeader(
            title = I18n.tri("抖音无水印", "Douyin No-Watermark", "Douyin ไร้ลายน้ำ"),
            modifier = headerModifier,
            onBack = onBack,
            trailing = if (onBack == null) {
                { MenuButton(onClick = onMenuClick) }
            } else null,
        )
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 6.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            DouyinHeroCard()

            val fieldShape = RoundedCornerShape(24.dp)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(fieldShape)
                    .background(if (IsDark) Color(0xFF1C1C22) else Color.White)
                    .border(1.dp, GlassEdge, fieldShape)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    I18n.tri("抖音分享链接", "Douyin share link", "ลิงก์แชร์ Douyin"),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = InkGray,
                )
                OutlinedTextField(
                    value = link,
                    onValueChange = { link = it.take(500) },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text(
                            "https://v.douyin.com/…",
                            fontSize = 13.sp,
                            color = InkGray,
                            maxLines = 1,
                        )
                    },
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
                    shape = RoundedCornerShape(14.dp),
                    minLines = 1,
                    maxLines = 3,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    singleLine = false,
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LiquidOutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val text = cm?.primaryClip?.takeIf { it.itemCount > 0 }
                                ?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().trim()
                            if (text.isNotEmpty()) {
                                link = text
                                message = null
                            } else {
                                setMsg(
                                    I18n.tri("剪贴板是空的", "Clipboard is empty", "คลิปบอร์ดว่างเปล่า"),
                                    error = true,
                                )
                            }
                        },
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(
                            I18n.tri("粘贴", "Paste", "วาง"),
                            fontSize = 14.sp,
                            color = DouyinRed,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    LiquidButton(
                        onClick = { startParse() },
                        enabled = !busy,
                        modifier = Modifier.weight(1.4f).height(46.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DouyinRed,
                            contentColor = Color.White,
                        ),
                    ) {
                        if (busy) {
                            CircularProgressIndicator(
                                Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White,
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            if (busy) I18n.tri("解析中…", "Parsing…", "กำลังแยกข้อมูล…")
                            else I18n.tri("解析无水印", "Parse", "แยกข้อมูล"),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            message?.let { msg ->
                val bg = if (isError) {
                    if (IsDark) Color(0xFF3A2226) else Color(0xFFFFECEC)
                } else {
                    if (IsDark) Color(0xFF361B22) else DouyinRedSoft
                }
                val fg = if (isError) {
                    if (IsDark) Color(0xFFFFA8A8) else Color(0xFFB42318)
                } else {
                    if (IsDark) Color(0xFFFFA3B5) else Color(0xFFB01F43)
                }
                Surface(shape = RoundedCornerShape(14.dp), color = bg) {
                    Text(
                        msg,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = fg,
                    )
                }
            }

            parsed?.let { p ->
                val shape = RoundedCornerShape(20.dp)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(if (IsDark) Color(0xFF1C1C22) else Color.White)
                        .border(1.dp, GlassEdge, shape)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        p.author.ifBlank { I18n.tri("抖音作品", "Douyin post", "โพสต์ Douyin") },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = InkDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (p.desc.isNotBlank()) {
                        Text(
                            p.desc,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = InkGray,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        I18n.tri(
                            "无水印内容 · ${p.items.size} 项",
                            "No-watermark items · ${p.items.size}",
                            "รายการไร้ลายน้ำ · ${p.items.size}",
                        ),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = InkDark,
                        modifier = Modifier.weight(1f),
                    )
                    LiquidButton(
                        onClick = { requestSave(p.items, all = true) },
                        enabled = !savingAll && savingKey == null,
                        modifier = Modifier.height(36.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DouyinRed,
                            contentColor = Color.White,
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                    ) {
                        if (savingAll) {
                            CircularProgressIndicator(
                                Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = Color.White,
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            if (savingAll) I18n.tri("保存中…", "Saving…", "กำลังบันทึก…")
                            else I18n.tri("全部保存", "Save all", "บันทึกทั้งหมด"),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                p.items.forEachIndexed { index, item ->
                    DouyinMediaCard(
                        index = index,
                        item = item,
                        saving = savingKey == itemKey(item) || savingAll,
                        onSave = { requestSave(listOf(item), all = false) },
                    )
                }
            }

            Text(
                I18n.tri(
                    "只支持公开分享链接（抖音 → 分享 → 复制链接）；私密、已删除或链接失效时无法解析。图片保存到 Pictures/福信口袋，视频保存到 Movies/福信口袋。",
                    "Only public share links work (Douyin → Share → Copy link); private, deleted or expired posts cannot be parsed. Images go to Pictures/福信口袋, videos to Movies/福信口袋.",
                    "ใช้ได้เฉพาะลิงก์แชร์สาธารณะ (Douyin → แชร์ → คัดลอกลิงก์) โพสต์ส่วนตัว/ถูกลบ/ลิงก์หมดอายุจะแยกไม่ได้ ภาพบันทึกที่ Pictures/福信口袋 วิดีโอบันทึกที่ Movies/福信口袋",
                ),
                fontSize = 11.5.sp,
                lineHeight = 17.sp,
                color = InkGray,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun DouyinHeroCard() {
    Box(
        Modifier
            .fillMaxWidth()
            .whiteGlassCard(RoundedCornerShape(28.dp))
    ) {
        Row(
            Modifier.fillMaxWidth().padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.douyin_icon),
                contentDescription = null,
                modifier = Modifier.size(60.dp).clip(CircleShape),
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    I18n.tri("抖音无水印", "Douyin No-Watermark", "Douyin ไร้ลายน้ำ"),
                    color = InkDark,
                    fontSize = 20.sp,
                    lineHeight = 25.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    I18n.tri(
                        "粘贴分享链接，解析无水印视频 / 图文 / 实况并保存到相册，全程在手机上完成。",
                        "Paste a share link to extract watermark-free videos, images and live clips, then save them to gallery on your phone.",
                        "วางลิงก์แชร์เพื่อแยกวิดีโอ ภาพ และคลิปไลฟ์ไร้ลายน้ำ แล้วบันทึกลงอัลบั้มบนมือถือ",
                    ),
                    color = InkMid,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                )
            }
        }
    }
}

@Composable
private fun rememberDouyinThumb(url: String): ImageBitmap? {
    var bmp by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) {
        if (url.isBlank()) {
            bmp = null
            return@LaunchedEffect
        }
        bmp = withContext(Dispatchers.IO) {
            runCatching { DouyinNoWm.loadThumb(url)?.asImageBitmap() }.getOrNull()
        }
    }
    return bmp
}

@Composable
private fun DouyinMediaCard(
    index: Int,
    item: DouyinNoWm.MediaItem,
    saving: Boolean,
    onSave: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    val thumbUrl = item.thumbUrl.ifBlank {
        if (item.kind == DouyinNoWm.MediaKind.IMAGE) item.url else ""
    }
    val thumb = rememberDouyinThumb(thumbUrl)
    val isVideo = item.kind != DouyinNoWm.MediaKind.IMAGE
    val title = when (item.kind) {
        DouyinNoWm.MediaKind.VIDEO -> I18n.tri("无水印视频", "No-watermark video", "วิดีโอไร้ลายน้ำ")
        DouyinNoWm.MediaKind.LIVE -> I18n.tri("实况短片", "Live clip", "คลิปไลฟ์")
        DouyinNoWm.MediaKind.IMAGE -> I18n.tri("无水印图片", "No-watermark image", "ภาพไร้ลายน้ำ")
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (IsDark) Color(0xFF1C1C22) else Color.White)
            .border(1.dp, GlassEdge, shape)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(240.dp)
                .background(if (IsDark) Color(0xFF111116) else Color(0xFFF2F4F8)),
            contentAlignment = Alignment.Center,
        ) {
            if (thumb != null) {
                Image(
                    bitmap = thumb,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (thumbUrl.isNotBlank()) {
                CircularProgressIndicator(
                    Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                    color = DouyinRed,
                )
            } else {
                Text(
                    if (isVideo) "▶" else "…",
                    fontSize = 42.sp,
                    color = InkGray,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = InkDark,
                )
                Spacer(Modifier.height(2.dp))
                val dim = if (item.width != null && item.height != null) "${item.width}×${item.height}" else "—"
                val format = if (isVideo) "MP4" else DouyinNoWm.extOf(item.url).uppercase()
                Text(
                    "#${index + 1} · $dim · $format",
                    fontSize = 11.5.sp,
                    color = InkGray,
                )
            }
            Spacer(Modifier.width(10.dp))
            LiquidButton(
                onClick = onSave,
                enabled = !saving,
                modifier = Modifier.height(36.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = DouyinRed,
                    contentColor = Color.White,
                ),
                contentPadding = PaddingValues(horizontal = 14.dp),
            ) {
                if (saving) {
                    CircularProgressIndicator(
                        Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    when {
                        saving -> I18n.tri("保存中…", "Saving…", "กำลังบันทึก…")
                        isVideo -> I18n.tri("保存视频", "Save video", "บันทึกวิดีโอ")
                        else -> I18n.tri("保存", "Save", "บันทึก")
                    },
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
