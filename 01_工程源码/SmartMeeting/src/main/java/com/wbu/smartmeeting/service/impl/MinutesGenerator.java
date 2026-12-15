package com.wbu.smartmeeting.service.impl;

import com.wbu.smartmeeting.model.Meeting;
import com.wbu.smartmeeting.model.MeetingMember;
import com.wbu.smartmeeting.model.TranscribeResult;
import com.wbu.smartmeeting.model.TranscriptionSegment;
import com.wbu.smartmeeting.util.DateUtil;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 会议纪要文本生成器（模板严格按 02_系统架构设计.md §6.3，纯函数、可单测）。
 *
 * <pre>
 *                           智能会议纪要
 * ============================================================
 * 会议标题：第15周项目评审
 * 会议号：482930175
 * 主持人：秦永双
 * 参会人：秦永双、张涵、滕轩
 * 开始时间：2026-12-18 19:30:12
 * 结束时间：2026-12-18 19:52:40
 * 录制文件：recordings/meeting_482930175.mp4
 * 转写模型：small（本地 faster-whisper，language=zh）
 * 关键词：项目、评审、进度、分工、答辩
 * 生成时间：2026-12-18 19:55:03
 * ------------------------------------------------------------
 * 【转写全文】
 * [00:00:03] 大家好，今天评审一下项目进度……
 * [00:01:12] 首先请张涵说一下会议模块……
 * ------------------------------------------------------------
 * 说明：本纪要正文由本地 Whisper 自动转写，未经人工校对，仅供回忆参考；
 *       关键结论请以录音/录像文件为准。
 * </pre>
 *
 * <p>说明：为便于 CJK 字体下的对齐与自动化断言，§6.3 原文的“两列对齐空格”简化为<b>每行一个字段</b>
 * （字段名与顺序、分隔线、免责行一字未改）。缺失字段统一写「（无）」。</p>
 */
public final class MinutesGenerator {

    /** 抬头居中标题（26 个空格 + 标题）。 */
    public static final String HEADER_TITLE = "                          智能会议纪要";

    /** 分隔线：= 60 个。 */
    public static final String LINE_EQUALS = "=".repeat(60);

    /** 分隔线：- 60 个。 */
    public static final String LINE_DASH = "-".repeat(60);

    /** 转写全文段标题。 */
    public static final String SECTION_TRANSCRIPT = "【转写全文】";

    /** 免责行（TC-21 断言）。 */
    public static final String DISCLAIMER =
            "说明：本纪要正文由本地 Whisper 自动转写，未经人工校对，仅供回忆参考；" + System.lineSeparator()
                    + "      关键结论请以录音/录像文件为准。";

    /** 缺失字段占位。 */
    public static final String EMPTY = "（无）";

    private MinutesGenerator() {
    }

    /**
     * 转写正文（落 {@code t_minutes.content}）：有 segments 则每段一行 {@code [hh:mm:ss] 文本}；
     * 无 segments 则整段纯文本（<b>不编造时间戳</b>）。
     */
    public static String buildTranscript(TranscribeResult result) {
        if (result == null) {
            return "";
        }
        if (result.hasSegments()) {
            StringBuilder sb = new StringBuilder();
            for (TranscriptionSegment seg : result.segments()) {
                sb.append(DateUtil.formatTimestamp(seg.startMs())).append(' ').append(seg.text()).append('\n');
            }
            return sb.toString().stripTrailing();
        }
        return result.text() == null ? "" : result.text().trim();
    }

    /**
     * 「转写模型」行的取值，如 {@code small（本地 faster-whisper，language=zh）}。
     *
     * @param model    模型名（small / whisper-1 / mock）
     * @param provider whisper.provider（local / openai / mock）
     * @param language 语言代码（zh）
     */
    public static String describeModel(String model, String provider, String language) {
        String m = (model == null || model.isBlank()) ? "whisper" : model.trim();
        String lang = (language == null || language.isBlank()) ? "zh" : language.trim();
        String p = provider == null ? "local" : provider.trim().toLowerCase();
        String source = switch (p) {
            case "local" -> "本地 faster-whisper";
            case "openai" -> "OpenAI 兼容接口";
            case "mock" -> "Mock 模拟（非真实转写）";
            default -> p;
        };
        return m + "（" + source + "，language=" + lang + "）";
    }

    /**
     * 便捷重载：从成员列表推导主持人姓名与参会人姓名。
     *
     * @param members 参会人列表（{@link MeetingMember#getMemberName()} 已由 DAO 联表带出）
     */
    public static String build(Meeting meeting, List<MeetingMember> members, TranscribeResult result,
                               String keywords, String modelLabel, LocalDateTime generateTime) {
        List<String> names = new ArrayList<>();
        String hostName = null;
        if (members != null) {
            for (MeetingMember m : members) {
                if (m == null || m.getMemberName() == null || m.getMemberName().isBlank()) {
                    continue;
                }
                names.add(m.getMemberName());
                if (m.isHost() && hostName == null) {
                    hostName = m.getMemberName();
                }
            }
        }
        return buildBody(meeting, names, hostName, result, keywords, modelLabel, generateTime);
    }

    /**
     * 生成整篇纪要文本（写入 {@code minutes/meeting_{会议号}.txt}，UTF-8）。
     *
     * @param meeting      会议（取标题/会议号/起止时间/录制路径）
     * @param memberNames  参会人姓名（主持人置顶；顿号连接）
     * @param hostName     主持人姓名
     * @param result       转写结果
     * @param keywords     关键词串（英文逗号分隔；此处渲染为顿号）
     * @param modelLabel   「转写模型」行内容（见 {@link #describeModel}）
     * @param generateTime 生成时间
     */
    public static String buildBody(Meeting meeting, List<String> memberNames, String hostName,
                                   TranscribeResult result, String keywords, String modelLabel,
                                   LocalDateTime generateTime) {
        String nl = System.lineSeparator();
        StringBuilder sb = new StringBuilder(4096);
        sb.append(HEADER_TITLE).append(nl);
        sb.append(LINE_EQUALS).append(nl);
        sb.append("会议标题：").append(orEmpty(meeting == null ? null : meeting.getTitle())).append(nl);
        sb.append("会议号：").append(orEmpty(meeting == null ? null : meeting.getMeetingNo())).append(nl);
        sb.append("主持人：").append(orEmpty(hostName)).append(nl);
        sb.append("参会人：").append(memberNames == null || memberNames.isEmpty()
                ? EMPTY : String.join("、", memberNames)).append(nl);
        sb.append("开始时间：").append(orEmpty(meeting == null ? null : meeting.getActualStartTime())).append(nl);
        sb.append("结束时间：").append(orEmpty(meeting == null ? null : meeting.getActualEndTime())).append(nl);
        sb.append("录制文件：").append(orEmpty(meeting == null ? null : meeting.getRecordingPath())).append(nl);
        sb.append("转写模型：").append(orEmpty(modelLabel)).append(nl);
        sb.append("关键词：").append(renderKeywords(keywords)).append(nl);
        sb.append("生成时间：").append(DateUtil.format(generateTime)).append(nl);
        sb.append(LINE_DASH).append(nl);
        sb.append(SECTION_TRANSCRIPT).append(nl);
        sb.append(buildTranscript(result)).append(nl);
        sb.append(LINE_DASH).append(nl);
        sb.append(DISCLAIMER).append(nl);
        return sb.toString();
    }

    /** 关键词渲染：库里的英文逗号换成中文顿号（空则「（无）」）。 */
    static String renderKeywords(String keywords) {
        if (keywords == null || keywords.isBlank()) {
            return EMPTY;
        }
        String s = keywords.trim().replace("，", ",");
        List<String> parts = new ArrayList<>();
        for (String part : s.split(",")) {
            if (!part.isBlank()) {
                parts.add(part.trim());
            }
        }
        return parts.isEmpty() ? EMPTY : String.join("、", parts);
    }

    private static String orEmpty(String value) {
        return value == null || value.isBlank() ? EMPTY : value;
    }

    private static String orEmpty(LocalDateTime value) {
        return value == null ? EMPTY : DateUtil.format(value);
    }
}
