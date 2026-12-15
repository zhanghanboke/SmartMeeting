package com.wbu.smartmeeting.service.impl;

import com.wbu.smartmeeting.model.Meeting;
import com.wbu.smartmeeting.model.MeetingMember;
import com.wbu.smartmeeting.model.TranscribeResult;
import com.wbu.smartmeeting.model.TranscriptionSegment;
import com.wbu.smartmeeting.model.enums.MeetingRole;
import com.wbu.smartmeeting.model.enums.MeetingStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * MinutesGenerator 单元测试：模板字段齐全、时间戳行、无 segments 不编造时间戳、免责行、缺失字段占位。
 */
class MinutesGeneratorTest {

    private static Meeting demoMeeting() {
        Meeting m = new Meeting();
        m.setId(1L);
        m.setMeetingNo("482930175");
        m.setTitle("第15周项目评审");
        m.setHostUserId(1L);
        m.setStatus(MeetingStatus.ENDED);
        m.setActualStartTime(LocalDateTime.of(2026, 12, 18, 19, 30, 12));
        m.setActualEndTime(LocalDateTime.of(2026, 12, 18, 19, 52, 40));
        m.setRecordingPath("recordings/meeting_482930175.mp4");
        return m;
    }

    private static MeetingMember member(String name, MeetingRole role) {
        MeetingMember mm = new MeetingMember();
        mm.setMemberName(name);
        mm.setRole(role);
        return mm;
    }

    private static TranscribeResult withSegments() {
        return new TranscribeResult("大家好，今天评审一下项目进度。首先请张涵说一下会议模块。", 1234L, "small",
                List.of(new TranscriptionSegment(3000L, 9000L, "大家好，今天评审一下项目进度。"),
                        new TranscriptionSegment(72000L, 90000L, "首先请张涵说一下会议模块。")));
    }

    @Test
    @DisplayName("buildTranscript：有 segments 时每段一行 [hh:mm:ss] 文本")
    void transcriptWithSegments() {
        String text = MinutesGenerator.buildTranscript(withSegments());
        assertTrue(text.contains("[00:00:03] 大家好，今天评审一下项目进度。"), text);
        assertTrue(text.contains("[00:01:12] 首先请张涵说一下会议模块。"), text);
        assertEquals(2, text.lines().count());
    }

    @Test
    @DisplayName("buildTranscript：无 segments 时整段纯文本，不编造时间戳")
    void transcriptWithoutSegments() {
        TranscribeResult r = TranscribeResult.ofText("纯文本转写结果", 100L, "small");
        String text = MinutesGenerator.buildTranscript(r);
        assertEquals("纯文本转写结果", text);
        assertFalse(text.contains("["), "不得编造时间戳");
    }

    @Test
    @DisplayName("build：整篇模板字段齐全 + 分隔线 + 免责行")
    void buildBodyTemplate() {
        List<MeetingMember> members = List.of(member("秦永双", MeetingRole.HOST), member("张涵", MeetingRole.PARTICIPANT),
                member("滕轩", MeetingRole.PARTICIPANT));
        String body = MinutesGenerator.build(demoMeeting(), members, withSegments(),
                "秦永双,张涵,滕轩,项目,评审", "small（本地 faster-whisper，language=zh）",
                LocalDateTime.of(2026, 12, 18, 19, 55, 3));

        assertTrue(body.startsWith(MinutesGenerator.HEADER_TITLE), "首行应为居中的「智能会议纪要」");
        assertTrue(body.contains("智能会议纪要"));
        assertTrue(body.contains(MinutesGenerator.LINE_EQUALS), "应有 === 分隔线");
        assertTrue(body.contains(MinutesGenerator.LINE_DASH), "应有 --- 分隔线");
        assertTrue(body.contains("会议标题：第15周项目评审"));
        assertTrue(body.contains("会议号：482930175"));
        assertTrue(body.contains("主持人：秦永双"));
        assertTrue(body.contains("参会人：秦永双、张涵、滕轩"));
        assertTrue(body.contains("开始时间：2026-12-18 19:30:12"));
        assertTrue(body.contains("结束时间：2026-12-18 19:52:40"));
        assertTrue(body.contains("录制文件：recordings/meeting_482930175.mp4"));
        assertTrue(body.contains("转写模型：small（本地 faster-whisper，language=zh）"));
        assertTrue(body.contains("关键词：秦永双、张涵、滕轩、项目、评审"), "关键词应渲染为顿号分隔");
        assertTrue(body.contains("生成时间：2026-12-18 19:55:03"));
        assertTrue(body.contains("【转写全文】"));
        assertTrue(body.contains("[00:00:03] 大家好，今天评审一下项目进度。"));
        assertTrue(body.contains("本纪要正文由本地 Whisper 自动转写，未经人工校对，仅供回忆参考"));
        assertTrue(body.contains("关键结论请以录音/录像文件为准"));
        // 字段顺序：会议标题在会议号之前，关键词在生成时间之前
        assertTrue(body.indexOf("会议标题：") < body.indexOf("会议号："));
        assertTrue(body.indexOf("关键词：") < body.indexOf("生成时间："));
        assertTrue(body.indexOf("生成时间：") < body.indexOf("【转写全文】"));
    }

    @Test
    @DisplayName("build：缺失字段统一写「（无）」")
    void buildBodyMissingFields() {
        Meeting m = new Meeting();
        m.setMeetingNo("482930175");
        String body = MinutesGenerator.buildBody(m, List.of(), null, TranscribeResult.ofText("正文", 1L, "small"), null, null, null);
        assertTrue(body.contains("会议标题：（无）"));
        assertTrue(body.contains("主持人：（无）"));
        assertTrue(body.contains("参会人：（无）"));
        assertTrue(body.contains("开始时间：（无）"));
        assertTrue(body.contains("结束时间：（无）"));
        assertTrue(body.contains("录制文件：（无）"));
        assertTrue(body.contains("转写模型：（无）"));
        assertTrue(body.contains("关键词：（无）"));
        assertTrue(body.contains("生成时间：（无）"));
        assertTrue(body.contains("【转写全文】" + System.lineSeparator() + "正文"), "无 segments 时正文整段写入");
    }

    @Test
    @DisplayName("describeModel：三种来源文案")
    void describeModel() {
        assertEquals("small（本地 faster-whisper，language=zh）", MinutesGenerator.describeModel("small", "local", "zh"));
        assertEquals("whisper-1（OpenAI 兼容接口，language=zh）", MinutesGenerator.describeModel("whisper-1", "openai", "zh"));
        assertTrue(MinutesGenerator.describeModel("mock", "mock", "zh").contains("Mock 模拟"));
        assertEquals("whisper（本地 faster-whisper，language=zh）", MinutesGenerator.describeModel(null, "local", null));
    }
}
