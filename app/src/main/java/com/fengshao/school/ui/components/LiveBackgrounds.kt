package com.fengshao.school.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fengshao.school.data.log.AppLog as Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

/** 实况背景对应的循环视频文件名（与静态封面同目录、同版本号管理） */
fun liveFileFor(fileName: String): String =
    fileName.substringBeforeLast('.') + "_live.mp4"

private const val MAX_EMBED_SCAN_BYTES = 25 * 1024 * 1024
private const val MAX_VIDEO_BYTES = 200L * 1024 * 1024

private fun isMp4At(bytes: ByteArray, pos: Int): Boolean =
    pos >= 0 && pos + 8 <= bytes.size &&
        bytes[pos + 4] == 'f'.code.toByte() && bytes[pos + 5] == 't'.code.toByte() &&
        bytes[pos + 6] == 'y'.code.toByte() && bytes[pos + 7] == 'p'.code.toByte()

private fun containsAscii(bytes: ByteArray, start: Int, text: String): Boolean {
    val needle = text.toByteArray(Charsets.ISO_8859_1)
    if (needle.isEmpty() || bytes.size - start < needle.size) return false
    outer@ for (i in start..(bytes.size - needle.size)) {
        if (bytes[i] != needle[0]) continue
        for (j in 1 until needle.size) {
            if (bytes[i + j] != needle[j]) continue@outer
        }
        return true
    }
    return false
}

private fun hasMp4Boxes(bytes: ByteArray, start: Int): Boolean =
    containsAscii(bytes, start, "moov") && containsAscii(bytes, start, "mdat")

/** 从实况照片（JPEG + 追加 MP4）里找出内嵌视频；直接选的视频则原样返回。 */
internal fun findEmbeddedMp4(bytes: ByteArray): ByteArray? {
    if (bytes.size > MAX_EMBED_SCAN_BYTES) return null
    if (isMp4At(bytes, 0)) return bytes
    // 1) 优先读 XMP 里的 MicroVideoOffset（从文件末尾往前数的视频长度）
    val headLen = minOf(bytes.size, 131072)
    val head = String(bytes, 0, headLen, Charsets.ISO_8859_1)
    val offsetMatch = Regex("MicroVideoOffset\\s*=\\s*[\"'](\\d+)[\"']").find(head)
    if (offsetMatch != null) {
        val offset = offsetMatch.groupValues[1].toLongOrNull()?.toInt() ?: 0
        if (offset in 8..bytes.size) {
            val start = bytes.size - offset
            if (isMp4At(bytes, start) && hasMp4Boxes(bytes, start)) {
                return bytes.copyOfRange(start, bytes.size)
            }
        }
    }
    // 2) 兜底：扫描合法 ftyp box。实况图通常在 JPEG EOI(FFD9) 后直接追加完整 MP4，
    //    MP4 由 ftyp + moov + mdat 等多个 box 组成，不能用「首 box 大小等于文件尾」判断
    var i = 4
    while (i + 4 <= bytes.size) {
        if (bytes[i] == 'f'.code.toByte() && bytes[i + 1] == 't'.code.toByte() &&
            bytes[i + 2] == 'y'.code.toByte() && bytes[i + 3] == 'p'.code.toByte()
        ) {
            val start = i - 4
            val size = ((bytes[start].toInt() and 0xFF) shl 24) or
                ((bytes[start + 1].toInt() and 0xFF) shl 16) or
                ((bytes[start + 2].toInt() and 0xFF) shl 8) or
                (bytes[start + 3].toInt() and 0xFF)
            val afterJpegEnd = start >= 2 &&
                bytes[start - 2] == 0xFF.toByte() && bytes[start - 1] == 0xD9.toByte()
            val boxLookValid = size in 16..(bytes.size - start)
            if (afterJpegEnd || boxLookValid) {
                if (hasMp4Boxes(bytes, start)) return bytes.copyOfRange(start, bytes.size)
            }
        }
        i++
    }
    return null
}

/** 流式复制到文件，带大小上限；失败清理半成品。 */
private fun copyUriToFile(context: Context, uri: Uri, outFile: File, maxBytes: Long): Boolean = runCatching {
    context.contentResolver.openInputStream(uri)?.use { input ->
        outFile.parentFile?.mkdirs()
        var total = 0L
        FileOutputStream(outFile).use { output ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                if (total > maxBytes) return@use false
                output.write(buf, 0, n)
            }
        }
        total > 0L
    } ?: false
}.getOrElse {
    runCatching { outFile.delete() }
    false
}

/** 读取图片前段字节用于实况扫描；超过上限返回 null（不把大图整份读进内存）。 */
private fun readUriPrefix(context: Context, uri: Uri, maxBytes: Int): ByteArray? = runCatching {
    context.contentResolver.openInputStream(uri)?.use { input ->
        val out = ByteArrayOutputStream(256 * 1024)
        val buf = ByteArray(32 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > maxBytes) return@use null
            out.write(buf, 0, n)
        }
        out.toByteArray()
    }
}.getOrNull()

private fun savePoster(context: Context, fileName: String, bitmap: Bitmap, quality: Int, maxSide: Int): Boolean =
    runCatching {
        val maxEdge = max(bitmap.width, bitmap.height).coerceAtLeast(1)
        val scaled = if (maxEdge > maxSide) {
            val s = maxSide.toFloat() / maxEdge
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * s).toInt().coerceAtLeast(1),
                (bitmap.height * s).toInt().coerceAtLeast(1),
                true,
            )
        } else bitmap
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        if (scaled !== bitmap) scaled.recycle()
        val bytes = out.toByteArray()
        File(context.filesDir, fileName).writeBytes(bytes)
        bytes.isNotEmpty()
    }.onFailure {
        Log.w("ThemeMedia", "save_post_fail file=$fileName ${it.javaClass.simpleName}: ${it.message}")
    }.getOrDefault(false)

private fun scalePoster(raw: Bitmap, maxSide: Int): Bitmap {
    val maxEdge = max(raw.width, raw.height).coerceAtLeast(1)
    if (maxEdge <= maxSide) return raw
    val s = maxSide.toFloat() / maxEdge
    val scaled = runCatching {
        Bitmap.createScaledBitmap(
            raw,
            (raw.width * s).toInt().coerceAtLeast(1),
            (raw.height * s).toInt().coerceAtLeast(1),
            true,
        )
    }.getOrNull()
    if (scaled != null) raw.recycle()
    return scaled ?: raw
}

/** 多种方式取视频首帧，尽量兼容 HEVC / 搜索关键帧失败等机型差异。 */
private fun firstFrame(mmr: MediaMetadataRetriever): Bitmap? {
    runCatching { mmr.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) }.getOrNull()?.let { return it }
    runCatching { mmr.getFrameAtTime(0L) }.getOrNull()?.let { return it }
    runCatching { mmr.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST) }.getOrNull()?.let { return it }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        runCatching { mmr.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 1280, 1280) }.getOrNull()?.let { return it }
    }
    return null
}

private fun extractPosterFromFile(videoFile: File, maxSide: Int): Bitmap? {
    if (!videoFile.isFile || videoFile.length() <= 0L) return null
    val mmr = MediaMetadataRetriever()
    return try {
        mmr.setDataSource(videoFile.absolutePath)
        firstFrame(mmr)?.let { scalePoster(it, maxSide) }
    } catch (e: Throwable) {
        Log.w("ThemeMedia", "poster_file_fail file=${videoFile.name} ${e.javaClass.simpleName}: ${e.message}")
        null
    } finally {
        runCatching { mmr.release() }
    }
}

/** 从视频取首帧并缩放到 maxSide 内，避免 4K 首帧位图内存峰值；优先系统缩略图（HEVC 更稳）。 */
private fun extractVideoPoster(context: Context, uri: Uri, videoFile: File, maxSide: Int): Bitmap? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        runCatching {
            context.contentResolver.loadThumbnail(uri, android.util.Size(maxSide, maxSide), null)
        }.getOrNull()?.let { return scalePoster(it, maxSide) }
    }
    val mmr = MediaMetadataRetriever()
    val fromUri = try {
        mmr.setDataSource(context, uri)
        firstFrame(mmr)?.let { scalePoster(it, maxSide) }
    } catch (_: Throwable) {
        null
    } finally {
        runCatching { mmr.release() }
    }
    if (fromUri != null) return fromUri
    extractPosterFromFile(videoFile, maxSide)?.let { return it }
    Log.w("ThemeMedia", "poster_extract_fail file=${videoFile.name} bytes=${videoFile.length()}")
    return null
}

/** 解码图片：先 BitmapFactory 两遍采样，失败再退化 ImageDecoder（兼容 HEIC/HEIF/广色域）。 */
private fun decodeScaledBitmap(context: Context, uri: Uri, maxSide: Int): Bitmap? {
    val fromFactory: Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, bounds)
        } ?: return@runCatching null
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while (bounds.outWidth / sample > maxSide || bounds.outHeight / sample > maxSide) sample *= 2
        val decoded = context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return@runCatching null
        scalePoster(decoded, maxSide)
    }.getOrNull()
    if (fromFactory != null) return fromFactory
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val fromDecoder: Bitmap? = runCatching {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val w = info.size.width.coerceAtLeast(1)
                val h = info.size.height.coerceAtLeast(1)
                val maxEdge = max(w, h)
                if (maxEdge > maxSide) {
                    val s = maxSide.toFloat() / maxEdge
                    decoder.setTargetSize((w * s).toInt().coerceAtLeast(1), (h * s).toInt().coerceAtLeast(1))
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
            scalePoster(decoded, maxSide)
        }.onFailure {
            Log.w("ThemeMedia", "image_decoder_fail ${it.javaClass.simpleName}: ${it.message}")
        }.getOrNull()
        if (fromDecoder != null) return fromDecoder
    }
    return null
}

/**
 * 统一保存自定义背景：支持普通图片、实况照片（JPEG 内嵌 MP4）、直接选择的视频。
 * 视频走流式落盘，不整文件读入内存；实况扫描仅对 ≤25MB 图片执行；首帧先缩放再存。
 */
fun saveThemeMedia(
    context: Context,
    uri: Uri,
    fileName: String,
    maxSide: Int = 1600,
    quality: Int = 88,
): Boolean {
    val started = System.currentTimeMillis()
    val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
    val liveFile = File(context.filesDir, liveFileFor(fileName))
    val looksVideo = mime.startsWith("video/")
    Log.event("ThemeMedia", "save_media_start", "file" to fileName, "mime" to mime.ifBlank { "?" }, "branch" to if (looksVideo) "video" else "image")
    if (looksVideo) {
        if (!copyUriToFile(context, uri, liveFile, MAX_VIDEO_BYTES)) {
            Log.w("ThemeMedia", "save_media_fail file=$fileName copy_video_failed")
            return false
        }
        val poster = extractVideoPoster(context, uri, liveFile, maxSide)
        if (poster != null) {
            savePoster(context, fileName, poster, quality, maxSide)
            runCatching { poster.recycle() }
        } else {
            Log.w("ThemeMedia", "video_poster_missing file=$fileName bytes=${liveFile.length()}（保留旧封面作兜底）")
        }
        val posterLen = File(context.filesDir, fileName).takeIf { it.isFile }?.length() ?: 0L
        val liveLen = liveFile.length()
        Log.event(
            "ThemeMedia", "save_media_done",
            "file" to fileName, "branch" to "video", "liveBytes" to liveLen,
            "posterBytes" to posterLen, "elapsedMs" to (System.currentTimeMillis() - started),
        )
        return liveLen > 0L
    }
    val decoded = decodeScaledBitmap(context, uri, maxSide)
    var imageOk = false
    if (decoded != null) {
        imageOk = savePoster(context, fileName, decoded, quality, maxSide)
        runCatching { decoded.recycle() }
    } else {
        Log.w("ThemeMedia", "image_decode_fail file=$fileName mime=${mime.ifBlank { "?" }}")
    }
    val bytes = runCatching { readUriPrefix(context, uri, MAX_EMBED_SCAN_BYTES) }.getOrNull()
    val mp4 = bytes?.let { b ->
        runCatching { findEmbeddedMp4(b) }.onFailure {
            Log.w("ThemeMedia", "embedded_mp4_scan_fail file=$fileName ${it.javaClass.simpleName}: ${it.message}")
        }.getOrNull()
    }
    var liveOk = false
    if (mp4 != null) {
        liveOk = runCatching {
            liveFile.writeBytes(mp4)
            liveFile.length() > 0L
        }.onFailure {
            Log.w("ThemeMedia", "live_write_fail file=$fileName ${it.javaClass.simpleName}: ${it.message}")
        }.getOrDefault(false)
        if (!imageOk) {
            // 图片本身解码失败时，用内嵌视频首帧兜底生成静态图，避免实况背景没有底图
            val fallbackPoster = extractPosterFromFile(liveFile, maxSide)
            if (fallbackPoster != null) {
                imageOk = savePoster(context, fileName, fallbackPoster, quality, maxSide)
                runCatching { fallbackPoster.recycle() }
                Log.w("ThemeMedia", "poster_from_video_fallback file=$fileName ok=$imageOk")
            }
        }
    } else if (imageOk) {
        // 新的静态图替换旧的实况视频
        runCatching { liveFile.delete() }
        liveOk = false
    }
    val posterLen = File(context.filesDir, fileName).takeIf { it.isFile }?.length() ?: 0L
    val liveLen = liveFile.takeIf { it.isFile }?.length() ?: 0L
    Log.event(
        "ThemeMedia", "save_media_done",
        "file" to fileName, "branch" to "image", "mime" to mime.ifBlank { "?" },
        "imageOk" to imageOk, "mp4Found" to (mp4 != null), "liveBytes" to liveLen,
        "posterBytes" to posterLen, "elapsedMs" to (System.currentTimeMillis() - started),
    )
    return imageOk || (mp4 != null && liveOk && liveLen > 0L)
}

/** 读取当前自定义背景的实况视频路径；未自定义或非实况返回 null。 */
@Composable
fun rememberThemeLivePath(fileName: String, version: Long): String? {
    val context = LocalContext.current
    var path by remember(fileName) { mutableStateOf<String?>(null) }
    LaunchedEffect(fileName, version) {
        path = withContext(Dispatchers.IO) {
            if (version <= 0L) null
            else File(context.filesDir, liveFileFor(fileName))
                .takeIf { it.isFile && it.length() > 0L }
                ?.absolutePath
        }
    }
    return path
}

/**
 * 双 TextureView 交叉淡入实现无缝循环：主播放器接近结尾前 280ms 预启动备用播放器并淡入，
 * 淡入完成后主备角色互换并回卷旧播放器；备用解码失败时退化为单播放器 isLooping。
 * 不可见/后台时释放全部 MediaPlayer，避免占用硬件解码器。
 */
private class CrossfadeVideoView(context: Context) : android.widget.FrameLayout(context) {
    private val views = arrayOf(TextureView(context), TextureView(context))
    private val surfaces = arrayOfNulls<Surface>(2)
    private val players = arrayOfNulls<MediaPlayer>(2)
    private val prepared = booleanArrayOf(false, false)
    private val failed = booleanArrayOf(false, false)
    private val videoW = intArrayOf(0, 0)
    private val videoH = intArrayOf(0, 0)
    private var front = 0
    private var source: String? = null
    private var playing = false
    private var fading = false
    private var crossfadeSupported = true
    private var fadeAnim: android.animation.ValueAnimator? = null
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val ticker = Runnable { onTick() }
    private var tickRunning = false
    var onReady: () -> Unit = {}
    var onError: (Int, Int) -> Unit = { _, _ -> }

    init {
        for (i in 0 until 2) {
            val tv = views[i]
            tv.alpha = if (i == 0) 1f else 0f
            addView(tv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            tv.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                    surfaces[i] = Surface(st)
                    if (playing) openPlayer(i)
                }
                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                    applyMatrix(i)
                }
                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                    releasePlayer(i)
                    surfaces[i] = null
                    return true
                }
                override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
            }
        }
    }

    fun setSource(path: String) {
        if (source == path) return
        source = path
        releaseAll()
        crossfadeSupported = true
        front = 0
        views[0].alpha = 1f
        views[1].alpha = 0f
        if (playing) {
            openPlayer(0)
            openPlayer(1)
        }
    }

    fun setPlaying(want: Boolean) {
        if (playing == want) return
        playing = want
        if (want) {
            if (source != null) {
                openPlayer(0)
                openPlayer(1)
            }
            startTicker()
        } else {
            stopTicker()
            releaseAll()
        }
    }

    private fun openPlayer(index: Int) {
        val path = source ?: return
        if (players[index] != null || failed[index]) return
        val surface = surfaces[index] ?: return
        runCatching {
            val mp = MediaPlayer()
            mp.setDataSource(path)
            mp.setSurface(surface)
            mp.setVolume(0f, 0f)
            mp.isLooping = false
            mp.setOnVideoSizeChangedListener { _, w, h ->
                videoW[index] = w
                videoH[index] = h
                applyMatrix(index)
            }
            mp.setOnPreparedListener { preparedMp ->
                prepared[index] = true
                if (index == front) {
                    if (!crossfadeSupported) preparedMp.isLooping = true
                    preparedMp.start()
                    onReady()
                    startTicker()
                }
            }
            mp.setOnCompletionListener { completed ->
                if (index == front && !fading) {
                    // 极短片段或备用未就绪时兜底自循环
                    runCatching {
                        completed.seekTo(0)
                        completed.start()
                    }
                }
            }
            mp.setOnErrorListener { _, what, extra ->
                Log.w("ThemeMedia", "media_player_error file=${File(path).name} index=$index what=$what extra=$extra")
                failed[index] = true
                releasePlayer(index)
                if (index == front) {
                    onError(what, extra)
                } else {
                    // 备用解码器不可用（低端机单解码器）→ 主播放器退化单路循环
                    crossfadeSupported = false
                    players[front]?.let { runCatching { it.isLooping = true } }
                    views[front].alpha = 1f
                    views[1 - front].alpha = 0f
                }
                true
            }
            mp.prepareAsync()
            players[index] = mp
        }.onFailure {
            Log.w("ThemeMedia", "media_player_open_fail file=${File(path).name} index=$index ${it.javaClass.simpleName}: ${it.message}")
            failed[index] = true
            if (index == front) onError(-1, -1)
        }
    }

    private fun startTicker() {
        if (tickRunning) return
        tickRunning = true
        handler.postDelayed(ticker, 30L)
    }

    private fun stopTicker() {
        tickRunning = false
        handler.removeCallbacks(ticker)
    }

    private fun onTick() {
        if (!tickRunning) return
        handler.postDelayed(ticker, 30L)
        if (!playing || fading || source == null) return
        val mp = players[front] ?: return
        val dur = runCatching { mp.duration }.getOrDefault(0)
        val pos = runCatching { mp.currentPosition }.getOrDefault(0)
        if (dur <= 0 || pos < dur - FADE_MS) return
        val other = 1 - front
        val standby = players[other]
        if (crossfadeSupported && standby != null && prepared[other] && !failed[other]) {
            fading = true
            val standbyMp = standby
            runCatching {
                standbyMp.seekTo(0)
                standbyMp.start()
            }
            views[other].bringToFront()
            views[other].alpha = 0f // 由 ValueAnimator 从 0 渐变到 1
            fadeAnim?.cancel()
            fadeAnim = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                duration = FADE_MS.toLong()
                addUpdateListener { anim ->
                    views[other].alpha = anim.animatedValue as Float
                }
                addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) {
                        val old = other xor 1
                        // other 成为新前台；旧前台暂停并回卷等待下次交叉淡入
                        runCatching {
                            players[old]?.pause()
                            players[old]?.seekTo(0)
                        }
                        views[other].alpha = 1f
                        views[old].alpha = 0f
                        front = other
                        fading = false
                    }
                })
                start()
            }
        } else if (!fading) {
            // 备用不可用时直接回卷主播放器，并短暂加锁避免连续触发
            fading = true
            runCatching {
                mp.seekTo(0)
                mp.start()
            }
            handler.postDelayed({ fading = false }, FADE_MS.toLong())
        }
    }

    private fun applyMatrix(index: Int) {
        val tv = views[index]
        val vw = videoW[index]
        val vh = videoH[index]
        val viewW = tv.width.toFloat()
        val viewH = tv.height.toFloat()
        if (vw <= 0 || vh <= 0 || viewW <= 0f || viewH <= 0f) return
        val scale = max(viewW / vw, viewH / vh)
        val m = Matrix()
        m.setScale(vw * scale / viewW, vh * scale / viewH, viewW / 2f, viewH / 2f)
        tv.setTransform(m)
    }

    private fun releasePlayer(index: Int) {
        prepared[index] = false
        runCatching { players[index]?.release() }
        players[index] = null
    }

    private fun releaseAll() {
        fadeAnim?.cancel()
        fadeAnim = null
        fading = false
        failed[0] = false
        failed[1] = false
        releasePlayer(0)
        releasePlayer(1)
        front = 0
        views[0].alpha = 1f
        views[1].alpha = 0f
    }

    override fun onDetachedFromWindow() {
        stopTicker()
        releaseAll()
        super.onDetachedFromWindow()
    }
}

private const val FADE_MS = 280

/** 循环播放的静音实况背景（双播放器交叉淡入无缝循环）；失败回调 onPlaybackError。 */
@Composable
fun LiveVideoBackground(
    path: String,
    modifier: Modifier = Modifier,
    active: Boolean = true,
    alpha: Float = 1f,
    onPlaybackError: () -> Unit = {},
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var lifecycleResumed by remember { mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> lifecycleResumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> lifecycleResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // 同一路径文件被重新选择/替换时 lastModified 会变化，用它重置播放器与失败状态
    val stamp = runCatching { File(path).lastModified() }.getOrDefault(0L)
    val bytes = runCatching { File(path).length() }.getOrDefault(0L)
    var ready by remember(path, stamp) { mutableStateOf(false) }
    LaunchedEffect(path, stamp) {
        Log.event("ThemeMedia", "video_attach", "file" to File(path).name, "bytes" to bytes, "mtime" to stamp)
    }
    key(path, stamp) {
        AndroidView(
            modifier = modifier.graphicsLayer {
                this.alpha = if (ready) alpha.coerceIn(0f, 1f) else 0f
            },
            factory = { ctx ->
                CrossfadeVideoView(ctx).apply {
                    onReady = {
                        ready = true
                        Log.event("ThemeMedia", "video_ready", "file" to File(path).name, "bytes" to bytes)
                    }
                    onError = { what, extra ->
                        ready = false
                        Log.w("ThemeMedia", "video_playback_failed file=${File(path).name} bytes=$bytes what=$what extra=$extra")
                        onPlaybackError()
                    }
                    setSource(path)
                }
            },
            update = { view ->
                view.setSource(path)
                view.setPlaying(active && lifecycleResumed)
            },
        )
    }
}

/** 自定义背景渲染：静态图先铺底，实况视频播放成功后淡入；视频失败自动保留静态图。 */
@Composable
fun ThemeBackgroundMedia(
    bitmap: Bitmap?,
    livePath: String?,
    fit: String,
    modifier: Modifier = Modifier,
    active: Boolean = true,
    alpha: Float = 1f,
) {
    val liveStamp = livePath?.let { runCatching { File(it).lastModified() }.getOrDefault(0L) } ?: 0L
    var videoFailed by remember(livePath, liveStamp) { mutableStateOf(false) }
    Box(modifier) {
        if (bitmap != null) {
            if (alpha >= 0.999f) {
                ThemeBackgroundImage(bitmap, fit, Modifier.matchParentSize())
            } else {
                Image(
                    bitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = when (fit) {
                        "fill" -> ContentScale.FillWidth
                        "fit" -> ContentScale.Fit
                        "stretch" -> ContentScale.FillBounds
                        "center" -> ContentScale.None
                        else -> ContentScale.Crop
                    },
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer { this.alpha = alpha.coerceIn(0f, 1f) },
                )
            }
        }
        if (livePath != null && !videoFailed) {
            LiveVideoBackground(
                path = livePath,
                modifier = Modifier.matchParentSize(),
                active = active,
                alpha = alpha,
                onPlaybackError = { videoFailed = true },
            )
        }
    }
}
