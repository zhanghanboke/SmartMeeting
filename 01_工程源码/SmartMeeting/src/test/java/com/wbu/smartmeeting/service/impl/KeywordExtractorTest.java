package com.wbu.smartmeeting.service.impl;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * KeywordExtractor 单元测试：参会人姓名前置、中文 2~4 字 n-gram、停用词过滤、去冗余。
 */
class KeywordExtractorTest {

    private static final String TEXT = "大家好，今天我们评审一下项目进度。首先请张涵说一下会议模块的实现情况，"
            + "然后请秦永双补充需求分析和数据模型，最后滕轩准备系统测试用例。会议记录已经通过本地服务自动转写，"
            + "关键结论请以录制文件为准。项目进度评审很重要，项目评审结论要写进项目进度报告。";

    @Test
    @DisplayName("extract：参会人姓名必须排在最前面，且逗号分隔")
    void namesFirst() {
        String keywords = KeywordExtractor.extract("项目评审会议", TEXT, List.of("秦永双", "张涵", "滕轩"));
        String[] parts = keywords.split(",");
        assertEquals("秦永双", parts[0]);
        assertEquals("张涵", parts[1]);
        assertEquals("滕轩", parts[2]);
        assertTrue(parts.length > 3, "除姓名外还应抽出主题关键词：" + keywords);
        assertTrue(keywords.length() <= 255, "keywords 不得超过列宽 255");
    }

    @Test
    @DisplayName("extract：高频词「项目」「评审」应被抽出（含主题词加分）")
    void topKeywordsContainFrequentWords() {
        String keywords = KeywordExtractor.extract("项目评审会议", TEXT, List.of("秦永双"));
        assertTrue(keywords.contains("项目"), "应抽出「项目」：" + keywords);
        assertTrue(keywords.contains("评审"), "应抽出「评审」：" + keywords);
    }

    @Test
    @DisplayName("extract：关键词个数不超过 姓名数 + 8")
    void countLimit() {
        String keywords = KeywordExtractor.extract("项目评审会议", TEXT, List.of("秦永双", "张涵"));
        String[] parts = keywords.split(",");
        assertTrue(parts.length <= 10, "姓名 2 + 关键词最多 8，实际 " + parts.length + "：" + keywords);
    }

    @Test
    @DisplayName("extract：null / 空文本不抛异常，至少保留姓名")
    void nullSafe() {
        assertEquals("秦永双", KeywordExtractor.extract(null, null, List.of("秦永双")));
        assertEquals("", KeywordExtractor.extract(null, null, null));
        assertTrue(KeywordExtractor.topKeywords(null, 8).isEmpty());
        assertTrue(KeywordExtractor.topKeywords("   ", 8).isEmpty());
    }

    @Test
    @DisplayName("topKeywords：停用词与含虚词的 n-gram 被过滤")
    void stopWordsFiltered() {
        List<String> kws = KeywordExtractor.topKeywords("我们我们我们这个这个这个就是就是就是然后然后然后", 8);
        for (String kw : kws) {
            assertFalse(kw.contains("的"), "不应包含虚词：" + kw);
            assertFalse(kw.equals("我们") || kw.equals("这个") || kw.equals("就是") || kw.equals("然后"),
                    "停用词不应入选：" + kw);
        }
    }

    @Test
    @DisplayName("topKeywords：互为子串的冗余项只保留一个（不出现「项目」和「项目评审」并存）")
    void noRedundantSubstrings() {
        List<String> kws = KeywordExtractor.topKeywords("项目评审项目评审项目评审项目评审项目评审进度进度进度", 8);
        long conflict = 0;
        for (String a : kws) {
            for (String b : kws) {
                if (!a.equals(b) && a.contains(b)) {
                    conflict++;
                }
            }
        }
        assertEquals(0, conflict, "存在互为子串的冗余关键词：" + kws);
        assertTrue(kws.size() >= 1);
    }

    @Test
    @DisplayName("extract：姓名与关键词重复时只保留一次")
    void dedupeNameAndKeyword() {
        String keywords = KeywordExtractor.extract(null, "张涵张涵张涵张涵张涵项目项目项目", List.of("张涵"));
        String[] parts = keywords.split(",");
        long nameCount = 0;
        for (String p : parts) {
            if (p.equals("张涵")) {
                nameCount++;
            }
        }
        assertEquals(1, nameCount, "姓名不应重复出现：" + keywords);
    }

    @Test
    @DisplayName("chineseRuns：按非中文字符切出连续中文片段")
    void chineseRuns() {
        assertEquals(List.of("项目评审", "进度"), KeywordExtractor.chineseRuns("abc项目评审，123进度！"));
    }
}
