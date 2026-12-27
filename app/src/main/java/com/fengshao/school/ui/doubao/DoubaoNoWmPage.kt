package com.fengshao.school.ui.doubao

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.fengshao.school.R
import com.fengshao.school.data.doubao.DoubaoNoWm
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

private val DoubaoBlue = Color(0xFF3F6BFF)
private val DoubaoBlueSoft = Color(0xFFE9EFFF)

/**
 * 课程左侧抽屉 · 第四栏：豆包无水印原图。
 * 粘贴豆包公开分享链接 → 解析原图 → 预览并保存到相册。
 */
@Composable
fun DoubaoNoWmPage(
    modifier: Modifier = Modifier,
    headerModifier: Modifier = Modifier,
    onMenuClick: () -> Unit = {},
    onBack: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var link by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var savingUrl by remember { mutableStateOf<String?>(null) }
    var savingAll by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var items by remember { mutableStateOf<List<DoubaoNoWm.ImageItem>>(emptyList()) }

    fun setMsg(text: String, error: Boolean = false) {
        message = text
        isError = error
    }

    fun doSave(list: List<DoubaoNoWm.ImageItem>, all: Boolean) {
        if (list.isEmpty()) return
        com.fengshao.school.data.log.AppLog.event("Doubao", "save_start", "count" to list.size, "all" to all)
        scope.launch {
            if (all) savingAll = true else savingUrl = list.first().url
            var ok = 0
            var fail = 0
            withContext(Dispatchers.IO) {
                list.forEach { item ->
                    val saved = runCatching {
                        val bytes = DoubaoNoWm.download(item.url)
                        DoubaoNoWm.saveImageToGallery(context, bytes, DoubaoNoWm.extOf(item.url))
                    }.getOrDefault(false)
                    if (saved) ok++ else fail++
                }
            }
            if (all) savingAll = false else savingUrl = null
            com.fengshao.school.data.log.AppLog.event("Doubao", "save_done", "ok" to ok, "fail" to fail)
            if (fail == 0) {
                setMsg(
                    I18n.tri(
                        "已保存 $ok 张到相册（Pictures/福信口袋）",
                        "Saved $ok image(s) to Pictures/福信口袋",
                        "บันทึก $ok ภาพลงอัลบั้มแล้ว (Pictures/福信口袋)",
                    )
                )
                Toast.makeText(context, "已保存 $ok 张到相册", Toast.LENGTH_SHORT).show()
            } else {
                setMsg(
                    I18n.tri(
                        "已保存 $ok 张，$fail 张失败（可能是签名过期或网络中断）",
                        "Saved $ok, failed $fail (signature expired or network issue)",
                        "บันทึก $ok ภาพ ล้มเหลว $fail ภาพ",
                    ),
                    error = ok == 0,
                )
            }
        }
    }

    var pendingSave by remember { mutableStateOf<Pair<List<DoubaoNoWm.ImageItem>, Boolean>?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pending = pendingSave
        pendingSave = null
        if (granted && pending != null) {
            doSave(pending.first, pending.second)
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

    fun requestSave(list: List<DoubaoNoWm.ImageItem>, all: Boolean) {
        if (list.isEmpty()) return
        val needPerm = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        if (needPerm) {
            pendingSave = list to all
            permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            doSave(list, all)
        }
    }

    fun startParse() {
        val url = DoubaoNoWm.normalizeLink(link)
        if (url == null) {
            setMsg(
                I18n.tri(
                    "没识别到豆包分享链接，请粘贴形如 https://www.doubao.com/thread/xxxx 的链接",
                    "No Doubao share link found. Paste a link like https://www.doubao.com/thread/xxxx",
                    "ไม่พบลิงก์แชร์โต้วเปา กรุณาวางลิงก์รูปแบบ https://www.doubao.com/thread/xxxx",
                ),
                error = true,
            )
            return
        }
        busy = true
        message = null
        items = emptyList()
        com.fengshao.school.data.log.AppLog.event("Doubao", "parse_start")
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { DoubaoNoWm.resolve(url) }
            }
            busy = false
            result.onSuccess { list ->
                com.fengshao.school.data.log.AppLog.event("Doubao", "parse_ok", "count" to list.size)
                items = list
                if (list.isEmpty()) {
                    setMsg(
                        I18n.tri(
                            "这个分享链接里没解析到图片（可能是纯文字分享或链接已失效）",
                            "No images found in this share link (text-only or expired)",
                            "ไม่พบภาพในลิงก์แชร์นี้ (อาจเป็นข้อความล้วนหรือลิงก์หมดอายุ)",
                        ),
                        error = true,
                    )
                } else {
                    val noWm = list.count { it.original }
                    val wm = list.size - noWm
                    setMsg(
                        if (wm == 0) I18n.tri(
                            "解析成功：共 ${list.size} 张无水印图片",
                            "Parsed ${list.size} watermark-free image(s)",
                            "พบ ${list.size} ภาพไร้ลายน้ำ",
                        ) else I18n.tri(
                            "解析成功：共 ${list.size} 张（$noWm 张无水印，$wm 张可能带豆包水印）",
                            "Parsed ${list.size} image(s) ($noWm watermark-free, $wm may have Doubao watermark)",
                            "พบ ${list.size} ภาพ ($noWm ภาพไร้ลายน้ำ, $wm ภาพอาจมีลายน้ำโต้วเปา)",
                        )
                    )
                }
            }.onFailure { e ->
                com.fengshao.school.data.log.AppLog.w("Doubao", "parse_fail ${e.javaClass.simpleName}: ${e.message}")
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
            title = I18n.tri("豆包无水印", "Doubao No-Watermark", "โต้วเปาไร้ลายน้ำ"),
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
            DoubaoHeroCard()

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
                    I18n.tri("豆包分享链接", "Doubao share link", "ลิงก์แชร์โต้วเปา"),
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
                            "https://www.doubao.com/thread/…",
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
                            color = DoubaoBlue,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    LiquidButton(
                        onClick = { startParse() },
                        enabled = !busy,
                        modifier = Modifier.weight(1.4f).height(46.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DoubaoBlue,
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
                            else I18n.tri("解析无水印图", "Parse images", "แยกภาพ"),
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
                    if (IsDark) Color(0xFF1B2A4A) else DoubaoBlueSoft
                }
                val fg = if (isError) {
                    if (IsDark) Color(0xFFFFA8A8) else Color(0xFFB42318)
                } else {
                    if (IsDark) Color(0xFF9DB8FF) else Color(0xFF2447B8)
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

            if (items.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val noWmCount = items.count { it.original }
                    val wmCount = items.size - noWmCount
                    Text(
                        if (wmCount == 0) I18n.tri(
                            "无水印原图 · ${items.size} 张",
                            "No-watermark images · ${items.size}",
                            "ภาพไร้ลายน้ำ · ${items.size}",
                        ) else I18n.tri(
                            "解析结果 · ${items.size} 张（$noWmCount 张无水印 / $wmCount 张可能带豆包水印）",
                            "Parsed · ${items.size} ($noWmCount watermark-free / $wmCount may have watermark)",
                            "ผลลัพธ์ · ${items.size} ($noWmCount ไร้ลายน้ำ / $wmCount อาจมีลายน้ำ)",
                        ),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = InkDark,
                        modifier = Modifier.weight(1f),
                    )
                    LiquidButton(
                        onClick = { requestSave(items, all = true) },
                        enabled = !savingAll && savingUrl == null,
                        modifier = Modifier.height(36.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DoubaoBlue,
                            contentColor = Color.White,
                        ),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp),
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
                items.forEachIndexed { index, item ->
                    DoubaoImageCard(
                        index = index,
                        item = item,
                        saving = savingUrl == item.url || savingAll,
                        onSave = { requestSave(listOf(item), all = false) },
                    )
                }
            }

            Text(
                I18n.tri(
                    "只支持公开分享链接（豆包 → 分享 → 复制链接）；分享被撤销或设为私有时链接会失效。解析到的原图直接保存到相册，不做任何修图。",
                    "Only public share links work (Doubao → Share → Copy link); revoked or private shares stop working. Images are saved to gallery as-is, with no editing.",
                    "ใช้ได้เฉพาะลิงก์แชร์สาธารณะ (โต้วเปา → แชร์ → คัดลอกลิงก์) หากลิงก์ถูกยกเลิกหรือตั้งเป็นส่วนตัวจะใช้ไม่ได้ ภาพจะถูกบันทึกลงอัลบั้มตามต้นฉบับ",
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
private fun DoubaoHeroCard() {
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
                painter = painterResource(R.drawable.doubao_icon),
                contentDescription = null,
                modifier = Modifier.size(60.dp).clip(CircleShape),
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    I18n.tri("豆包无水印原图", "Doubao No-Watermark", "ภาพต้นฉบับไร้ลายน้ำโต้วเปา"),
                    color = InkDark,
                    fontSize = 20.sp,
                    lineHeight = 25.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    I18n.tri(
                        "粘贴分享链接，解析无水印原图并保存到相册，全程在手机上完成。",
                        "Paste a share link to extract watermark-free images and save them to gallery, all on your phone.",
                        "วางลิงก์แชร์เพื่อแยกภาพไร้ลายน้ำและบันทึกลงอัลบั้ม ทำได้บนมือถือทั้งหมด",
                    ),
                    color = InkMid,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                )
            }
        }
    }
}

private data class ThumbState(val bitmap: ImageBitmap, val width: Int, val height: Int)

@Composable
private fun rememberThumb(url: String): ThumbState? {
    var st by remember(url) { mutableStateOf<ThumbState?>(null) }
    LaunchedEffect(url) {
        st = withContext(Dispatchers.IO) {
            runCatching {
                DoubaoNoWm.loadThumbInfo(url)?.let {
                    ThumbState(it.bitmap.asImageBitmap(), it.width, it.height)
                }
            }.getOrNull()
        }
    }
    return st
}

@Composable
private fun DoubaoImageCard(
    index: Int,
    item: DoubaoNoWm.ImageItem,
    saving: Boolean,
    onSave: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    val thumb = rememberThumb(item.url)
    // 分享页 JSON 偶尔不给 width/height（带水印的 image_ori），用解码出来的真实尺寸兜底
    val imgW = item.width ?: thumb?.width
    val imgH = item.height ?: thumb?.height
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
                    bitmap = thumb.bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                CircularProgressIndicator(
                    Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                    color = DoubaoBlue,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                // 只有拿到 image_ori_raw（无水印原图）才敢写「无水印」；
                // 退回 image_ori 的那张本身带「豆包 AI 生成」水印，如实标注
                Text(
                    if (item.original) I18n.tri("无水印原图", "No-watermark original", "ภาพต้นฉบับไร้ลายน้ำ")
                    else I18n.tri("原图 · 可能含豆包水印", "Original · may have Doubao watermark", "ภาพต้นฉบับ · อาจมีลายน้ำโต้วเปา"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = InkDark,
                )
                Spacer(Modifier.height(2.dp))
                val dim = if (imgW != null && imgH != null) "${imgW}×${imgH}" else "—"
                Text(
                    "#${index + 1} · $dim · ${DoubaoNoWm.extOf(item.url).uppercase()}",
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
                    containerColor = DoubaoBlue,
                    contentColor = Color.White,
                ),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp),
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
                    if (saving) I18n.tri("保存中…", "Saving…", "กำลังบันทึก…")
                    else I18n.tri("保存", "Save", "บันทึก"),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
