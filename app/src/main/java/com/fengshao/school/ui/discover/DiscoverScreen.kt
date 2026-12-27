package com.fengshao.school.ui.discover
import com.fengshao.school.i18n.I18n
import com.fengshao.school.R

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import com.fengshao.school.ui.glass.LiquidTextButton
import com.fengshao.school.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fengshao.school.data.model.ChangeType
import com.fengshao.school.data.model.CourseChange
import com.fengshao.school.ui.MainViewModel
import com.fengshao.school.ui.stats.StatsContent
import com.fengshao.school.ui.theme.InkDark
import com.fengshao.school.ui.theme.IsDark
import com.fengshao.school.ui.theme.InkGray
import com.fengshao.school.ui.theme.InkMid
import com.fengshao.school.ui.theme.appBackground
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 卡片底色：与统计区包裹框一致 */
private val CARD: Color get() = if (IsDark) Color(0xFF1C1C20) else Color(0xFFFFFFFF)
private val TEXT_MAIN: Color get() = if (IsDark) Color(0xFFE8E9EE) else Color(0xFF1F2430)
private val TEXT_SUB: Color get() = if (IsDark) Color(0xFFA9B0BC) else Color(0xFF5B6472)
private val TEXT_WEAK: Color get() = if (IsDark) Color(0xFF828A9A) else Color(0xFF9AA3B2)
private val INDIGO = Color(0xFF4E6EF2)
private val GREEN_SOFT: Color get() = if (IsDark) Color(0xFF173428) else Color(0xFFE4F7EF)
private val GREEN_DEEP: Color get() = if (IsDark) Color(0xFF7FDCA8) else Color(0xFF179669)
private val AMBER_SOFT: Color get() = if (IsDark) Color(0xFF3A2E14) else Color(0xFFFEF3E0)
private val AMBER_DEEP: Color get() = if (IsDark) Color(0xFFFFC96B) else Color(0xFFB7791F)
private val RED_SOFT: Color get() = if (IsDark) Color(0xFF3A1F1F) else Color(0xFFFDECEC)
private val RED_DEEP: Color get() = if (IsDark) Color(0xFFF19994) else Color(0xFFD43C3C)

/**
 * 课程表洞察：课程异动（置顶）+ 课表统计，由抽拉卡片进入。
 * 整页 LazyColumn 滚动；课程异动与统计卡片统一使用统计区的 CARD 包裹框风格。
 */
@Composable
fun DiscoverScreen(
    viewModel: MainViewModel,
    onBack: (() -> Unit)? = null,
    headerModifier: Modifier = Modifier,
    onMenuClick: (() -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val changes = state.courseChanges
    val loaded = state.courseChangesLoaded

    // 进入页面 / 一次同步结束后重新读取
    LaunchedEffect(state.syncing, state.backgroundSyncing, state.settings.lastSyncAt) {
        if (!state.syncing && !state.backgroundSyncing) {
            viewModel.loadCourseChanges()
        }
    }

    LazyColumn(
        Modifier
            .fillMaxSize()
            .background(appBackground())
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        item {
            if (onMenuClick != null) {
                // 抽拉卡片宿主：与通知中心等页一致的右上角「=」菜单按钮
                Row(
                    headerModifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .padding(top = 6.dp)
                        .height(56.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            I18n.t(R.string.i18n_0194),
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            color = InkDark,
                        )
                        Text(
                            I18n.t(R.string.i18n_0195),
                            fontSize = 11.sp,
                            color = TEXT_WEAK,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    com.fengshao.school.ui.schedule.MenuButton(onClick = onMenuClick)
                }
            } else {
                onBack?.let { LiquidTextButton(onClick = it) { Text(I18n.t(R.string.i18n_0193), color = INDIGO) } }
                Spacer(Modifier.height(4.dp))
                Text(
                    I18n.t(R.string.i18n_0194),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = InkDark,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                Text(
                    I18n.t(R.string.i18n_0195),
                    fontSize = 12.sp,
                    color = TEXT_WEAK,
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .padding(top = 3.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
        }

        // ---- 课程异动（置顶，CARD 包裹框）----
        item {
            Column(
                Modifier
                    .padding(horizontal = 16.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CARD)
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.SwapHoriz,
                        contentDescription = null,
                        Modifier.size(22.dp),
                        tint = INDIGO,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(I18n.t(R.string.i18n_0196), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TEXT_MAIN)
                }
                Text(
                    I18n.t(R.string.i18n_0197),
                    fontSize = 11.sp,
                    color = TEXT_WEAK,
                    modifier = Modifier.padding(top = 3.dp),
                )
                Spacer(Modifier.height(12.dp))
                when {
                    state.syncing -> ChangeEmptyLine(I18n.t(R.string.i18n_0198))
                    changes.isEmpty() -> ChangeEmptyLine(if (loaded) I18n.t(R.string.i18n_0199) else I18n.t(R.string.i18n_0200))
                    else -> {
                        Text(
                            "最近一次同步 · ${changes.size} 条变化",
                            fontSize = 11.sp,
                            color = TEXT_WEAK,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                        changes.forEachIndexed { i, change ->
                            ChangeRow(change)
                            if (i != changes.lastIndex) {
                                Spacer(Modifier.height(10.dp))
                            }
                        }
                        Text(
                            I18n.t(R.string.i18n_0201),
                            fontSize = 10.sp,
                            color = TEXT_WEAK,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                }
            }
        }

        // ---- 课表统计（迁移自原「统计」页）----
        item {
            Spacer(Modifier.height(14.dp))
            StatsContent(viewModel)
        }
    }
}

/** 异动卡内的空态行 */
@Composable
private fun ChangeEmptyLine(text: String) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Outlined.SwapHoriz,
            null,
            Modifier.size(18.dp),
            tint = InkGray,
        )
        Spacer(Modifier.width(8.dp))
        Text(text, fontSize = 12.sp, color = InkGray)
    }
}

/** 异动条目行：不带自身卡片底，由外层 CARD 包裹 */
@Composable
private fun ChangeRow(change: CourseChange) {
    val (badgeBg, badgeColor, badgeText) = when (change.type) {
        ChangeType.ADDED -> Triple(GREEN_SOFT, GREEN_DEEP, I18n.t(R.string.i18n_0202))
        ChangeType.CHANGED -> Triple(AMBER_SOFT, AMBER_DEEP, I18n.t(R.string.i18n_0203))
        ChangeType.REMOVED -> Triple(RED_SOFT, RED_DEEP, I18n.t(R.string.i18n_0204))
        else -> Triple(if (IsDark) Color(0xFF2A2D36) else Color(0xFFEFF0F3), TEXT_SUB, I18n.t(R.string.i18n_0205))
    }
    val timeText = remember(change.detectedAt) {
        SimpleDateFormat("M.d HH:mm", Locale.CHINA).format(Date(change.detectedAt))
    }

    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .clip(CircleShape)
                .background(badgeBg)
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(badgeText, fontSize = 10.sp, fontWeight = FontWeight.Medium, color = badgeColor)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                change.course,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = InkDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                change.detail,
                fontSize = 12.sp,
                color = TEXT_SUB,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
            Text(
                timeText,
                fontSize = 10.sp,
                color = TEXT_WEAK,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
    }
}
