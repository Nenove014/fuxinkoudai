package com.fengshao.school.ui.dorm

import android.Manifest
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import com.fengshao.school.ui.glass.LiquidButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import com.fengshao.school.ui.glass.LiquidIconButton
import com.fengshao.school.ui.glass.whiteGlassCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fengshao.school.R
import com.fengshao.school.i18n.I18n
import com.fengshao.school.ui.MainViewModel
import com.fengshao.school.ui.profile.PROFILE_AVATAR_FILE
import com.fengshao.school.ui.profile.saveProfileAvatar
import com.fengshao.school.ui.schedule.DrawerPageHeader
import com.fengshao.school.ui.schedule.MenuButton
import com.fengshao.school.ui.theme.InkDark
import com.fengshao.school.ui.theme.InkMid
import com.fengshao.school.ui.theme.IsDark
import com.fengshao.school.ui.theme.appBackground
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 归寝打卡页独立头像文件；用户单独设置后优先于设置页的首页头像。 */
private const val DORM_AVATAR_FILE = "dorm_avatar_custom.jpg"

/**
 * 课程右侧抽屉 · 归寝打卡：
 * 签到页（考勤时间/宿舍范围/状态）+ 人像采集页 + 预览确认 + 上传提交。
 */
@Composable
fun DormCheckInPage(
    modifier: Modifier = Modifier,
    headerModifier: Modifier = Modifier,
    onMenuClick: () -> Unit = {},
    active: Boolean = true,
) {
    val context = LocalContext.current
    val model: DormCheckInViewModel = viewModel()
    val mainModel: MainViewModel = viewModel()
    val mainState by mainModel.state.collectAsStateWithLifecycle()
    val state by model.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var faceStep by remember { mutableStateOf(0) } // 0 签到页 / 1 人像采集引导 / 2 预览确认
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pendingPhotoFile by remember { mutableStateOf<File?>(null) }
    var submitting by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var showLogin by remember { mutableStateOf(false) }

    // 学生姓名旁头像：本页独立头像优先；未设置时回退读取「设置 → 主题 → 首页个人信息」头像；都未设置用默认灰头像
    var dormAvatar by remember { mutableStateOf<Bitmap?>(null) }
    var dormAvatarVersion by remember {
        mutableStateOf(if (File(context.filesDir, DORM_AVATAR_FILE).exists()) 1L else 0L)
    }
    LaunchedEffect(mainState.settings.profileAvatarVersion, dormAvatarVersion) {
        dormAvatar = withContext(Dispatchers.IO) {
            runCatching {
                val dormFile = File(context.filesDir, DORM_AVATAR_FILE)
                if (dormFile.exists()) {
                    BitmapFactory.decodeFile(dormFile.absolutePath)
                } else if (mainState.settings.profileAvatarVersion > 0L) {
                    BitmapFactory.decodeFile(File(context.filesDir, PROFILE_AVATAR_FILE).absolutePath)
                } else {
                    null
                }
            }.getOrNull()
        }
    }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    saveProfileAvatar(context, uri, DORM_AVATAR_FILE)
                }
                if (ok) {
                    dormAvatarVersion = System.currentTimeMillis()
                } else {
                    message = I18n.tri("头像保存失败，请重试", "Failed to save avatar", "บันทึกรูปโปรไฟล์ไม่สำเร็จ")
                }
            }
        }
    }

    val blePermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }
    var hasBlePerm by remember {
        mutableStateOf(
            blePermissions.all {
                ContextCompat.checkSelfPermission(context, it) == android.content.pm.PackageManager.PERMISSION_GRANTED
            }
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasBlePerm = blePermissions.all {
            ContextCompat.checkSelfPermission(context, it) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        model.onPageActive(active)
        model.refresh()
    }
    var askedScanPermission by remember { mutableStateOf(false) }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { ok ->
        val f = pendingPhotoFile
        if (ok && f != null && f.exists()) {
            // 采样解码（长边 ≤1280）避免整张原图进内存 OOM；读完即删缓存文件
            val bmp = runCatching { decodeFaceSampled(f, 1280) }.getOrNull()
            runCatching { f.delete() }
            pendingPhotoFile = null
            if (bmp != null) {
                previewBitmap = bmp
                faceStep = 2
            } else {
                message = I18n.tri("照片读取失败，请重新拍摄", "Failed to read photo, please retake", "อ่านรูปไม่สำเร็จ กรุณาถ่ายใหม่")
            }
        } else {
            runCatching { f?.delete() }
            pendingPhotoFile = null
        }
    }

    fun openCameraNow() {
        runCatching {
            val dir = File(context.cacheDir, "dorm_face").apply { mkdirs() }
            val file = File.createTempFile("face_", ".jpg", dir)
            pendingPhotoFile = file
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            cameraLauncher.launch(uri)
        }.onFailure {
            message = I18n.tri(
                "无法打开相机：${it.message ?: "请检查设备相机"}",
                "Failed to open camera: ${it.message ?: "check device camera"}",
                "เปิดกล้องไม่สำเร็จ: ${it.message ?: "ตรวจสอบกล้องอุปกรณ์"}",
            )
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            openCameraNow()
        } else {
            message = I18n.tri("需要相机权限才能进行人脸采集", "Camera permission is required for face capture", "ต้องอนุญาตใช้งานกล้องเพื่อเก็บภาพใบหน้า")
        }
    }

    fun launchCamera() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (granted) openCameraNow() else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    fun submitPhoto() {
        val bmp = previewBitmap ?: return
        if (submitting) return
        submitting = true
        message = null
        val base64 = runCatching {
            // 上传前再兜底压到长边 ≤1280、JPEG 80，避免大图 Base64 撑爆内存
            val scaled = if (maxOf(bmp.width, bmp.height) > 1280) {
                val ratio = 1280f / maxOf(bmp.width, bmp.height)
                Bitmap.createScaledBitmap(
                    bmp,
                    (bmp.width * ratio).toInt().coerceAtLeast(1),
                    (bmp.height * ratio).toInt().coerceAtLeast(1),
                    true,
                )
            } else bmp
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 80, out)
            if (scaled !== bmp) scaled.recycle()
            "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }.getOrNull()
        if (base64 == null) {
            submitting = false
            message = I18n.tri("照片编码失败，请重新拍摄", "Failed to encode photo, please retake", "เข้ารหัสรูปไม่สำเร็จ กรุณาถ่ายใหม่")
            return
        }
        model.submitFace(base64) { ok, msg ->
            submitting = false
            runCatching { pendingPhotoFile?.delete() }
            pendingPhotoFile = null
            if (ok) {
                faceStep = 0
                previewBitmap = null
                message = null
            } else {
                message = msg ?: I18n.tri("上传失败，请重试", "Upload failed, please try again", "อัปโหลดไม่สำเร็จ กรุณาลองใหม่")
            }
        }
    }

    // 进入本页加载数据；已登录且缺蓝牙/定位权限时自动请求一次（与官方打卡页一致）
    LaunchedEffect(active, state.loggedIn) {
        if (active) {
            model.onPageActive(true)
            model.ensureLoaded()
            if (state.loggedIn && !hasBlePerm && !askedScanPermission) {
                askedScanPermission = true
                val missing = blePermissions.filter {
                    ContextCompat.checkSelfPermission(context, it) != android.content.pm.PackageManager.PERMISSION_GRANTED
                }
                if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray())
            }
        } else {
            model.onPageActive(false)
        }
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            runCatching { pendingPhotoFile?.delete() }
            pendingPhotoFile = null
            model.onPageActive(false)
        }
    }
    // App 退后台/锁屏时停止轮询和 BLE 扫描，回到前台且页面仍可见时恢复
    val lifecycleOwner = LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner, active) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> model.onPageActive(false)
                Lifecycle.Event.ON_START -> if (active) model.onPageActive(true)
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // 时钟只驱动时间文本本身，页面其余部分不再每秒重组
    val nowTime by androidx.compose.runtime.produceState(initialValue = "") {
        if (!active) return@produceState
        val fmt = java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")
        while (true) {
            value = java.time.LocalTime.now().format(fmt)
            kotlinx.coroutines.delay(1000)
        }
    }

    val pageBg = Color(0xFFF2F3F7)
    val cardBg = if (IsDark) Color(0xFF1C1C22) else Color.White
    val timeBg = if (IsDark) {
        Brush.horizontalGradient(listOf(Color(0xFF243049), Color(0xFF1E2A40)))
    } else {
        Brush.horizontalGradient(listOf(Color(0xFFE9F2FF), Color(0xFFDCE9FF)))
    }
    val timeLabel = if (IsDark) Color(0xFF9CA9C4) else Color(0xFF5F6F8C)
    val timeValue = if (IsDark) Color(0xFFF2F5FA) else Color(0xFF141B26)
    val dateBg = if (IsDark) Color(0xFF262630) else Color(0xFFF5F6F8)
    val dateLabel = if (IsDark) Color(0xFFA8ACB6) else Color(0xFF6B7280)
    val dateValue = if (IsDark) Color(0xFFE8EAF0) else Color(0xFF3B4250)

    if (showLogin) {
        DormLoginPage(
            onCancel = { showLogin = false },
            onToken = { token ->
                showLogin = false
                model.loginWithToken(token)
            },
        )
        return
    }

    // 人像采集流程
    if (faceStep > 0) {
        Column(
            modifier
                .fillMaxSize()
                .background(if (IsDark) appBackground() else SolidColor(pageBg))
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiquidIconButton(onClick = {
                    if (!submitting) {
                        faceStep = 0
                        previewBitmap = null
                        message = null
                    }
                }) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = I18n.tri("返回", "Back", "กลับ"), tint = InkDark)
                }
                Text(
                    I18n.tri("人像采集", "Face Capture", "เก็บภาพใบหน้า"),
                    color = InkDark,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(48.dp))
            }

            if (faceStep == 1) {
                Column(
                    Modifier.fillMaxWidth().weight(1f).padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(18.dp))
                    Text(
                        I18n.tri(
                            "请正对屏幕并使脸位于取景框内",
                            "Face the screen and keep your face inside the frame",
                            "หันหน้าเข้าหาจอและวางใบหน้าไว้ในกรอบ",
                        ),
                        color = InkDark,
                        fontSize = 17.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(26.dp))
                    // 取景框示意
                    Box(
                        Modifier
                            .size(230.dp)
                            .clip(CircleShape)
                            .background(if (IsDark) Color(0xFF20242E) else Color(0xFFF0F5FF)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(172.dp)
                                .clip(RoundedCornerShape(28.dp))
                                .border(2.5.dp, Color(0xFF3F8CFF), RoundedCornerShape(28.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(R.drawable.dorm_avatar),
                                contentDescription = null,
                                modifier = Modifier.size(130.dp).clip(CircleShape),
                                contentScale = ContentScale.Crop,
                            )
                        }
                    }
                    Spacer(Modifier.height(26.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        FaceTip(I18n.tri("正对手机", "Face phone", "หันหน้าเข้าหาโทรศัพท์"))
                        FaceTip(I18n.tri("光线充足", "Good lighting", "แสงเพียงพอ"))
                        FaceTip(I18n.tri("放慢动作", "Slow movement", "ขยับช้าๆ"))
                    }
                    Spacer(Modifier.weight(1f))
                    LiquidButton(
                        onClick = { launchCamera() },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(25.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3F7BE8)),
                    ) {
                        Text(
                            I18n.tri("开启人脸识别采集", "Open Camera", "เปิดกล้องเก็บภาพใบหน้า"),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                }
            } else {
                Column(
                    Modifier.fillMaxWidth().weight(1f).padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(18.dp))
                    Text(
                        I18n.tri("确认照片", "Confirm Photo", "ยืนยันรูปถ่าย"),
                        color = InkDark,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(16.dp))
                    val bmp = previewBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .border(1.dp, if (IsDark) Color(0xFF2B2B35) else Color(0xFFE3E6EE), RoundedCornerShape(16.dp)),
                            contentScale = ContentScale.Fit,
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    message?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, color = Color(0xFFD14B3F), fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        LiquidButton(
                            onClick = { launchCamera() },
                            enabled = !submitting,
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (IsDark) Color(0xFF2A2A33) else Color(0xFFF0F2F6),
                                contentColor = InkDark,
                            ),
                        ) {
                            Text(I18n.tri("重新拍摄", "Retake", "ถ่ายใหม่"), fontSize = 15.sp)
                        }
                        LiquidButton(
                            onClick = { submitPhoto() },
                            enabled = !submitting,
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3F7BE8)),
                        ) {
                            if (submitting) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(
                                if (submitting) I18n.tri("上传中…", "Uploading…", "กำลังอัปโหลด…")
                                else I18n.tri("确定", "Confirm", "ยืนยัน"),
                                fontSize = 15.sp,
                                color = Color.White,
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        return
    }

    Column(
        modifier
            .fillMaxSize()
            .background(if (IsDark) appBackground() else SolidColor(pageBg))
            .statusBarsPadding()
    ) {
        DrawerPageHeader(
            title = I18n.tri("签到", "Check-in", "เช็คอิน"),
            modifier = headerModifier,
            trailing = { MenuButton(onClick = onMenuClick) },
        )
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ① 纯白液态玻璃个人信息卡
            Row(
                Modifier
                    .fillMaxWidth()
                    .whiteGlassCard(RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(if (IsDark) Color(0xFF33333D) else Color(0xFFE7EBF5))
                        .clickable {
                            avatarPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = dormAvatar
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = I18n.tri("更换头像", "Change avatar", "เปลี่ยนรูปโปรไฟล์"),
                            modifier = Modifier.size(58.dp).clip(CircleShape),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Image(
                            painter = painterResource(R.drawable.dorm_avatar),
                            contentDescription = I18n.tri("选择头像", "Pick avatar", "เลือกรูปโปรไฟล์"),
                            modifier = Modifier.size(58.dp).clip(CircleShape),
                            contentScale = ContentScale.Crop,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        state.studentName.ifBlank { "—" },
                        color = InkDark,
                        fontSize = 20.sp,
                        lineHeight = 25.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        state.bedInfo.ifBlank { if (state.loading) I18n.tri("加载中…", "Loading…", "กำลังโหลด…") else "" },
                        color = InkMid,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // ② 考勤主卡
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(cardBg)
                    .border(1.dp, if (IsDark) Color(0xFF2B2B35) else Color(0xFFE6E8EE), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(72.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(timeBg)
                ) {
                    Column(
                        Modifier.align(Alignment.CenterStart).padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            I18n.tri("今日考勤时间", "Today's Check-in Window", "เวลาลงชื่อวันนี้"),
                            color = timeLabel,
                            fontSize = 13.sp,
                            lineHeight = 17.sp,
                        )
                        Text(
                            state.ruleTime,
                            color = timeValue,
                            fontSize = 19.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Image(
                        painter = painterResource(R.drawable.dorm_time_bg),
                        contentDescription = null,
                        modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp).size(86.dp),
                        alpha = if (IsDark) 0.35f else 0.55f,
                    )
                }

                Box(
                    Modifier.fillMaxWidth().height(286.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        state.loading && state.studentName.isBlank() -> {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.5.dp, color = Color(0xFF4E7DE8))
                                Text(I18n.tri("加载中…", "Loading…", "กำลังโหลด…"), color = InkMid, fontSize = 13.sp)
                            }
                        }
                        state.error != null && state.studentName.isBlank() -> {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(state.error.orEmpty(), color = InkMid, fontSize = 14.sp)
                                Text(
                                    if (state.loggedIn) I18n.tri("点击重试", "Tap to retry", "แตะเพื่อลองใหม่")
                                    else I18n.tri("登录数字福信", "Sign in to Digital FJPIT", "เข้าสู่ระบบ Digital FJPIT"),
                                    color = Color(0xFF4E7DE8),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (IsDark) Color(0xFF25324A) else Color(0xFFE9F0FF))
                                        .clickable {
                                            if (state.loggedIn) model.refresh() else showLogin = true
                                        }
                                        .padding(horizontal = 14.dp, vertical = 7.dp),
                                )
                                if (state.loggedIn) {
                                    Text(
                                        I18n.tri("重新登录数字福信", "Sign in again", "เข้าสู่ระบบอีกครั้ง"),
                                        color = InkMid,
                                        fontSize = 12.sp,
                                        modifier = Modifier.clickable { showLogin = true }.padding(4.dp),
                                    )
                                }
                            }
                        }
                        state.showSignResult -> {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Image(
                                    painter = painterResource(R.drawable.dorm_sign_success),
                                    contentDescription = null,
                                    modifier = Modifier.size(172.dp),
                                )
                                Text(state.resultTitle, color = InkDark, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                        else -> {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                val enabled = !state.disabled
                                val circleColor = if (enabled) Color(0xFF4E7DE8) else Color(0xFF9CBDF5)
                                Box(
                                    Modifier
                                        .size(172.dp)
                                        .clip(CircleShape)
                                        .background(circleColor)
                                        .clickable(enabled = enabled) {
                                            message = null
                                            faceStep = 1
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            state.signText,
                                            color = Color.White,
                                            fontSize = 24.sp,
                                            lineHeight = 30.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            nowTime,
                                            color = Color.White.copy(alpha = 0.95f),
                                            fontSize = 16.sp,
                                            lineHeight = 21.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                }
                                Spacer(Modifier.height(30.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Image(
                                        painter = painterResource(
                                            if (state.currentStatus == 4) R.drawable.dorm_success else R.drawable.dorm_suggested
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        state.statusArr.getOrElse(state.currentStatus) { "" },
                                        color = if (IsDark) Color(0xFFA2A8B4) else Color(0xFF8C919A),
                                        fontSize = 13.sp,
                                        lineHeight = 17.sp,
                                    )
                                }
                                if (!hasBlePerm) {
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        I18n.tri("点击开启蓝牙/定位权限", "Tap to allow Bluetooth/Location", "แตะเพื่ออนุญาต Bluetooth/ตำแหน่ง"),
                                        color = Color(0xFF4E7DE8),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (IsDark) Color(0xFF25324A) else Color(0xFFE9F0FF))
                                            .clickable {
                                                val missing = blePermissions.filter {
                                                    ContextCompat.checkSelfPermission(context, it) != android.content.pm.PackageManager.PERMISSION_GRANTED
                                                }
                                                if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray())
                                                else {
                                                    hasBlePerm = true
                                                    model.onPageActive(active)
                                                    model.refresh()
                                                }
                                            }
                                            .padding(horizontal = 14.dp, vertical = 7.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(dateBg)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        I18n.tri("签到时间", "Check-in Time", "เวลาลงชื่อ"),
                        color = dateLabel,
                        fontSize = 13.sp,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        state.signTimeLabel,
                        color = dateValue,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun FaceTip(label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(Color(0xFFEAF2FF)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.dorm_avatar),
                contentDescription = null,
                tint = Color.Unspecified,
                modifier = Modifier.size(28.dp),
            )
        }
        Text(label, color = InkDark, fontSize = 12.sp)
    }
}

/** 采样解码本地照片（长边不超过 maxSide），避免整张原图进内存 */
private fun decodeFaceSampled(f: java.io.File, maxSide: Int): android.graphics.Bitmap? {
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    android.graphics.BitmapFactory.decodeFile(f.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > maxSide || bounds.outHeight / sample > maxSide) sample *= 2
    val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
    return android.graphics.BitmapFactory.decodeFile(f.absolutePath, opts)
}
