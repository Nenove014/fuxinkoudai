package com.fengshao.school.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.fengshao.school.R
import com.fengshao.school.ui.theme.IsDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/** 主题自定义图片文件名（都存应用 filesDir） */
const val DRAWER_BG_FILE = "drawer_bg.jpg"
/** 「我的」页头像背后的封面图（仿网易云头图） */
const val PROFILE_COVER_FILE = "profile_cover.jpg"
const val PAGE_BG_SCHEDULE_FILE = "page_bg_schedule.jpg"
const val PAGE_BG_ELEC_FILE = "page_bg_elec.jpg"
const val PAGE_BG_WASHER_FILE = "page_bg_washer.jpg"
const val PAGE_BG_PROFILE_FILE = "page_bg_profile.jpg"
const val SPLASH_IMG_FILE = "splash_image.jpg"
/** 启动图按屏幕尺寸预缩放后的缓存文件（冷启动优先读它） */
const val SPLASH_CACHE_FILE = "splash_cache.jpg"

fun pageBackgroundFile(page: Int): String = when (page) {
    1 -> PAGE_BG_ELEC_FILE
    2 -> PAGE_BG_WASHER_FILE
    3 -> PAGE_BG_PROFILE_FILE
    else -> PAGE_BG_SCHEDULE_FILE
}

/**
 * 通用主题图片保存：流式两遍解码（先读尺寸再按 inSampleSize 采样解码），不把整张原图读进内存；
 * 按最长边 maxSide 缩放后存 JPEG。
 */
fun saveThemeImage(
    context: Context,
    uri: Uri,
    fileName: String,
    maxSide: Int = 1600,
    quality: Int = 88,
): Boolean = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { input ->
        BitmapFactory.decodeStream(input, null, bounds)
    } ?: return false
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
    var sample = 1
    while (bounds.outWidth / sample > maxSide || bounds.outHeight / sample > maxSide) sample *= 2
    val decoded = context.contentResolver.openInputStream(uri)?.use { input ->
        BitmapFactory.decodeStream(input, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return false
    val maxEdge = maxOf(decoded.width, decoded.height).coerceAtLeast(1)
    val scaled = if (maxEdge > maxSide) {
        val s = maxSide.toFloat() / maxEdge
        Bitmap.createScaledBitmap(
            decoded,
            (decoded.width * s).toInt().coerceAtLeast(1),
            (decoded.height * s).toInt().coerceAtLeast(1),
            true,
        )
    } else decoded
    val out = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
    if (scaled !== decoded) scaled.recycle()
    decoded.recycle()
    File(context.filesDir, fileName).writeBytes(out.toByteArray())
    true
}.getOrDefault(false)

fun removeThemeImage(context: Context, fileName: String) {
    com.fengshao.school.data.log.AppLog.event("ThemeMedia", "theme_media_remove", "file" to fileName)
    runCatching { File(context.filesDir, fileName).delete() }
    runCatching { File(context.filesDir, liveFileFor(fileName)).delete() }
    if (fileName == SPLASH_IMG_FILE) {
        runCatching { File(context.filesDir, SPLASH_CACHE_FILE).delete() }
        runCatching { File(context.filesDir, "$SPLASH_CACHE_FILE.tmp").delete() }
    }
}

/**
 * 按当前屏幕尺寸预缩放启动图并写入缓存文件（只缩不放，留出充足清晰度）。
 * 在后台 IO 线程调用；缓存已存在且不旧于源图时直接跳过。
 */
fun prepareSplashCache(context: Context): Boolean = runCatching {
    val src = File(context.filesDir, SPLASH_IMG_FILE)
    if (!src.isFile) return false
    val dst = File(context.filesDir, SPLASH_CACHE_FILE)
    if (dst.isFile && dst.length() > 0L && dst.lastModified() >= src.lastModified()) return true
    val dm = context.resources.displayMetrics
    val maxScreen = maxOf(dm.widthPixels, dm.heightPixels).coerceAtLeast(1)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(src.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
    val srcMax = maxOf(bounds.outWidth, bounds.outHeight)
    var sample = 1
    while (srcMax / (sample * 2) >= maxScreen) sample *= 2
    val decoded = BitmapFactory.decodeFile(
        src.absolutePath,
        BitmapFactory.Options().apply { inSampleSize = sample },
    ) ?: return false
    val decodedMax = maxOf(decoded.width, decoded.height)
    val outBmp = if (decodedMax > maxScreen) {
        val s = maxScreen.toFloat() / decodedMax
        Bitmap.createScaledBitmap(
            decoded,
            (decoded.width * s).toInt().coerceAtLeast(1),
            (decoded.height * s).toInt().coerceAtLeast(1),
            true,
        )
    } else decoded
    val tmp = File(context.filesDir, "$SPLASH_CACHE_FILE.tmp")
    val compressed = runCatching {
        tmp.outputStream().use { out -> outBmp.compress(Bitmap.CompressFormat.JPEG, 88, out) }
    }.getOrDefault(false)
    if (outBmp !== decoded) outBmp.recycle()
    decoded.recycle()
    if (!compressed) {
        tmp.delete()
        return false
    }
    if (dst.exists()) dst.delete()
    var moved = tmp.renameTo(dst)
    if (!moved) {
        // 个别文件系统 rename 覆盖失败时退回复制
        moved = runCatching { tmp.copyTo(dst, overwrite = true); tmp.delete(); true }.getOrDefault(false)
    }
    if (moved) dst.setLastModified(src.lastModified())
    moved
}.getOrDefault(false)

/** 内置预设背景：页面背景默认奶龙，抽拉卡片默认小兔枕头；用户自定义后覆盖预设。 */
fun presetBackgroundRes(fileName: String): Int? = when (fileName) {
    PAGE_BG_SCHEDULE_FILE, PAGE_BG_ELEC_FILE, PAGE_BG_WASHER_FILE -> R.drawable.preset_bg_page
    DRAWER_BG_FILE -> R.drawable.preset_bg_drawer
    else -> null
}

/**
 * 背景位图共享缓存：多个页面（课程/电费/洗衣机/抽拉卡片）共用同一张解码结果，
 * 避免每个页面各解码一份大图；条数上限 8，淘汰后交给 GC（不在仍可能显示时主动 recycle）。
 */
private object ThemeBitmapCache {
    private val cache = android.util.LruCache<String, Bitmap>(8)

    @Synchronized
    fun getOrLoad(key: String, loader: () -> Bitmap?): Bitmap? {
        cache.get(key)?.let { if (!it.isRecycled) return it }
        val bmp = loader() ?: return null
        cache.put(key, bmp)
        return bmp
    }
}

/** 读取主题图片；未自定义（version <= 0）时回退到内置预设图；同一图共享一份解码结果。 */
@Composable
fun rememberThemeBackground(fileName: String, version: Long): Bitmap? {
    val context = LocalContext.current
    var bmp by remember(fileName) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(fileName, version) {
        val key = "$fileName|$version"
        bmp = withContext(Dispatchers.IO) {
            ThemeBitmapCache.getOrLoad(key) {
                if (version > 0L) {
                    runCatching {
                        BitmapFactory.decodeFile(File(context.filesDir, fileName).absolutePath)
                    }.getOrNull().also { bmp ->
                        if (bmp == null) {
                            com.fengshao.school.data.log.AppLog.w("ThemeMedia", "bg_decode_failed file=$fileName version=$version")
                        }
                    }
                } else {
                    presetBackgroundRes(fileName)?.let { res ->
                        runCatching { BitmapFactory.decodeResource(context.resources, res) }.getOrNull()
                    }
                }
            }
        }
    }
    return bmp
}

/**
 * 主题自定义图片统一渲染：按契合度显示（填充/适应/拉伸/平铺/居中/跨区）。
 * 调用方自己决定外层是否裁剪圆角/加蒙层。
 */
@Composable
fun ThemeBackgroundImage(bitmap: Bitmap, fit: String, modifier: Modifier = Modifier) {
    if (fit == "tile") {
        Canvas(modifier) {
            drawIntoCanvas { canvas ->
                val paint = android.graphics.Paint()
                paint.shader = android.graphics.BitmapShader(
                    bitmap,
                    android.graphics.Shader.TileMode.REPEAT,
                    android.graphics.Shader.TileMode.REPEAT,
                )
                canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
            }
        }
    } else {
        val scale = when (fit) {
            "fill" -> ContentScale.FillWidth
            "fit" -> ContentScale.Fit
            "stretch" -> ContentScale.FillBounds
            "center" -> ContentScale.None
            else -> ContentScale.Crop
        }
        Image(
            bitmap.asImageBitmap(),
            contentDescription = null,
            contentScale = scale,
            alignment = Alignment.Center,
            modifier = modifier,
        )
    }
}

/** 页面有自定义背景时，卡片表面透明度（供 LifeCard / SettingsSection 等读取） */
val LocalPageSurfaceAlpha = compositionLocalOf { 1f }

/** 页面背景层：按契合度/透明度显示的图片 + 轻薄主题色蒙层，保证正文可读同时让背景透出来。 */
@Composable
fun PageBackgroundLayer(
    bitmap: Bitmap?,
    fit: String = "crop",
    alpha: Float = 0.85f,
    modifier: Modifier = Modifier,
    veilAlpha: Float = -1f,
    livePath: String? = null,
    active: Boolean = true,
) {
    if (bitmap == null && livePath == null) return
    // 深色模式下自定义背景图必须压暗：否则浅色背景图上的白色文字（标题/副标题/卡片文字）看不清。
    // 亮色保持轻微白雾，深色至少叠一层暗遮罩，透明度越低遮罩越重。
    val defaultVeil = if (IsDark) {
        0.38f + 0.18f * (1f - alpha.coerceIn(0f, 1f))
    } else {
        0.16f * (1f - alpha.coerceIn(0f, 1f))
    }
    val veil = if (veilAlpha < 0f) defaultVeil else veilAlpha.coerceIn(0f, 1f)
    Box(modifier) {
        ThemeBackgroundMedia(
            bitmap = bitmap,
            livePath = livePath,
            fit = fit,
            modifier = Modifier.matchParentSize(),
            active = active,
            alpha = alpha.coerceIn(0f, 1f),
        )
        if (veil > 0f) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(if (IsDark) Color.Black.copy(alpha = veil) else Color.White.copy(alpha = veil))
            )
        }
    }
}
