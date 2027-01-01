package com.fengshao.school.data.notice

import com.fengshao.school.data.xuexitong.*

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * 用 42 条完全合成的样例通知做端到端回归：`xuexitong-notices.json` 中标题、正文、日期、
 * 发送者、课程名、通知 ID 与附件链接均为虚构占位值，仅保留通知解析需要的通用结构。
 *
 * 这里锁的是产品承诺本身：42 条样例通知 → 21 件任务（15 作业 + 6 考试），
 * 其中当前仍可做的作业 4 件；只要解析规则或去重逻辑退化，测试立刻红。
 */
class NoticeExtractSampleDataTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val now = ZonedDateTime.parse("2031-10-23T15:45:00+08:00[Asia/Shanghai]")
        .toInstant().toEpochMilli()

    private fun load(): List<XuexitongNotice> {
        val text = checkNotNull(javaClass.classLoader?.getResourceAsStream("xuexitong-notices.json")) {
            "缺少测试资源 xuexitong-notices.json"
        }.bufferedReader().readText()
        val array = JSONArray(text)
        return (0 until array.length()).map { index ->
            val o = array.getJSONObject(index)
            val title = o.optString("title")
            val content = o.optString("content")
            XuexitongNotice(
                id = o.optString("id"),
                title = title,
                content = content,
                sender = o.optString("sender"),
                timeText = o.optString("timeText"),
                timeMillis = runCatching {
                    ZonedDateTime.parse(
                        o.optString("timeText").replace(' ', 'T') + "+08:00[Asia/Shanghai]"
                    ).toInstant().toEpochMilli()
                }.getOrDefault(0L),
                category = NoticeFormat.classify(title, content),
                attachmentKind = o.optString("attachmentKind"),
                attachmentName = o.optString("attachmentName"),
                attachmentUrl = o.optString("attachmentUrl"),
            )
        }
    }

    @Test
    fun `42条通知压成21件作业考试任务`() {
        val notices = load()
        assertEquals(42, notices.size)
        val tasks = NoticeExtract.buildTasks(notices, now)
        // 27 条作业/考试通知 → 15 组作业 + 6 场考试；其余 15 条公告不产生待办
        assertEquals(21, tasks.size)
        assertEquals(15, tasks.count { it.kind == TaskKind.HOMEWORK })
    }

    @Test
    fun `当前仍可做的作业是4件`() {
        val tasks = NoticeExtract.buildTasks(load(), now)
        val open = tasks.filter {
            it.kind == TaskKind.HOMEWORK &&
                (it.status == TaskStatus.OPEN || it.status == TaskStatus.URGENT) &&
                !it.longWindow
        }
        assertEquals(
            listOf("第一单元练习", "基础练习一", "上机实验二", "第二单元练习"),
            open.map { it.title },
        )
    }

    @Test
    fun `两门自主考试被识别为长窗口`() {
        val tasks = NoticeExtract.buildTasks(load(), now)
        val long = tasks.filter { it.longWindow && it.status != TaskStatus.CLOSED }
        assertEquals(setOf("示例考试一", "示例考试二"), long.map { it.title }.toSet())
    }

    @Test
    fun `重复提醒合并后不再重复出现`() {
        val tasks = NoticeExtract.buildTasks(load(), now)
        val titles = tasks.filter { it.kind == TaskKind.HOMEWORK }.map { it.title }
        assertEquals("作业标题不应重复", titles.size, titles.toSet().size)
        assertTrue("应存在被合并的多条提醒", tasks.any { it.reminderCount >= 2 })
    }

    @Test
    fun `样例公告里能抽出5条课表异动`() {
        val changes = NoticeExtract.buildChanges(load())
        // 5 条 = 2 条可执行调课 + 1 条互调 + 1 条停课 + 1 条「去教务系统看」
        assertEquals(5, changes.size)
        assertEquals(2, changes.count { it.applicable })
        assertEquals(1, changes.count { it.kind == ChangeKind.SWAP })
        assertEquals(1, changes.count { it.kind == ChangeKind.CANCEL })
    }

    @Test
    fun `抽出的课表异动与人工核对结果一致`() {
        val changes = NoticeExtract.buildChanges(load()).associateBy { it.noticeId }

        val db = changes["0000000000000000000000000000000F"]!!
        assertEquals(ChangeKind.MOVE, db.kind)
        assertEquals("示例课程C", db.courseName)
        assertEquals("2031-09-23", db.toDate.toString())
        assertEquals(3, db.toStartPeriod)
        assertEquals(5, db.toEndPeriod)
        assertEquals("示例楼K708", db.place)

        val se = changes["00000000000000000000000000000008"]!!
        assertEquals(ChangeKind.MOVE, se.kind)
        assertEquals("示例课程D", se.courseName)
        assertEquals("2031-10-18", se.toDate.toString())

        val swap = changes["00000000000000000000000000000009"]!!
        assertEquals(ChangeKind.SWAP, swap.kind)
        assertTrue(!swap.applicable)

        val cancel = changes["00000000000000000000000000000015"]!!
        assertEquals(ChangeKind.CANCEL, cancel.kind)
        assertTrue(!cancel.applicable)
    }
}
