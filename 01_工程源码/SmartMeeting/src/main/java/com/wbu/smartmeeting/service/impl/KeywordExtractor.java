package com.wbu.smartmeeting.service.impl;

import java.text.Collator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 关键词抽取器（纯函数、可单测）。
 *
 * <p>算法（02 §6.3）：对中文文本滑窗取 2~4 字 n-gram 统计频次 -> 过滤停用词/含虚词的字/重复字 ->
 * 按频次（同频取更长、再取字典序）排序 -> 取 top8 并去掉互为子串的冗余项。
 * 最后<b>把主持人 + 参会人姓名前置</b>并以英文逗号拼接（落 {@code t_minutes.keywords}，
 * 保证“按参会人姓名查”能命中，见架构 §7 搜索口径）。</p>
 */
public final class KeywordExtractor {

    /** n-gram 最小/最大长度。 */
    private static final int MIN_N = 2;
    private static final int MAX_N = 4;
    /** 关键词个数上限。 */
    private static final int TOP_N = 8;
    /** t_minutes.keywords 列宽。 */
    private static final int KEYWORDS_MAX_LENGTH = 255;

    /** 高频虚词/口水词（长度 ≥2 的整词停用）。 */
    private static final Set<String> STOP_WORDS = Set.copyOf(List.of(
            "我们", "你们", "他们", "大家", "这个", "那个", "这些", "那些", "就是", "然后", "所以", "因为",
            "但是", "不过", "而且", "如果", "还是", "可以", "没有", "什么", "这样", "那样", "一个", "一下",
            "现在", "时候", "已经", "关于", "以及", "或者", "其实", "应该", "可能", "需要", "不是", "进行",
            "今天", "那么", "这里", "那里", "怎么样", "是不是", "有没有", "一下子", "这样的",
            "首先", "其次", "最后", "另外", "同时", "通过", "对于", "由于", "为了", "只是"));

    /** 单字虚词：n-gram 里出现这些字直接丢弃。 */
    private static final String STOP_CHARS = "的了着吗呢吧啊嗯哦呀么嘛啦";

    private KeywordExtractor() {
    }

    /**
     * 抽取关键词串（英文逗号分隔；最前面是参会人姓名）。
     *
     * @param title       会议主题（并入语料，提升主题词权重）
     * @param text        转写正文
     * @param memberNames 参会人姓名（主持人已含在内；按列表顺序前置）
     * @return 形如 {@code 秦永双,张涵,滕轩,项目,评审,进度}；永不为 null
     */
    public static String extract(String title, String text, List<String> memberNames) {
        StringBuilder corpus = new StringBuilder();
        if (title != null) {
            corpus.append(title);
        }
        if (text != null) {
            corpus.append('。').append(text);
        }
        List<String> keywords = topKeywords(corpus.toString(), TOP_N);

        LinkedHashSet<String> all = new LinkedHashSet<>();
        if (memberNames != null) {
            for (String name : memberNames) {
                if (name != null && !name.isBlank()) {
                    all.add(name.trim());
                }
            }
        }
        for (String kw : keywords) {
            if (all.contains(kw)) {
                continue;
            }
            boolean covered = false;
            for (String selected : all) {
                if (selected.contains(kw)) {
                    covered = true;
                    break;
                }
            }
            if (!covered) {
                all.add(kw);
            }
        }
        return truncateByComma(String.join(",", all), KEYWORDS_MAX_LENGTH);
    }

    /**
     * 纯 n-gram 关键词抽取（不做姓名前置）。
     *
     * @param text 语料
     * @param topN 取前 N 个
     * @return 关键词列表（可能为空表）
     */
    public static List<String> topKeywords(String text, int topN) {
        if (text == null || text.isBlank() || topN <= 0) {
            return List.of();
        }
        Map<String, Integer> freq = new LinkedHashMap<>();
        for (String run : chineseRuns(text)) {
            int len = run.length();
            for (int n = MIN_N; n <= MAX_N; n++) {
                for (int i = 0; i + n <= len; i++) {
                    String gram = run.substring(i, i + n);
                    if (!isCandidate(gram)) {
                        continue;
                    }
                    freq.merge(gram, 1, Integer::sum);
                }
            }
        }
        if (freq.isEmpty()) {
            return List.of();
        }
        List<String> candidates = new ArrayList<>(freq.keySet());
        Collator collator = Collator.getInstance(Locale.CHINA);
        candidates.sort((a, b) -> {
            int byFreq = Integer.compare(freq.get(b), freq.get(a));
            if (byFreq != 0) {
                return byFreq;
            }
            int byLength = Integer.compare(b.length(), a.length());
            if (byLength != 0) {
                return byLength;
            }
            return collator.compare(a, b);
        });

        List<String> selected = new ArrayList<>();
        for (String candidate : candidates) {
            if (selected.size() >= topN) {
                break;
            }
            boolean redundant = false;
            for (String s : selected) {
                if (s.contains(candidate) || candidate.contains(s)) {
                    redundant = true;
                    break;
                }
            }
            if (!redundant) {
                selected.add(candidate);
            }
        }
        return selected;
    }

    /** 候选词过滤：非空、无虚词、非重复字、不在停用词表。 */
    private static boolean isCandidate(String gram) {
        if (gram.isEmpty()) {
            return false;
        }
        if (STOP_WORDS.contains(gram)) {
            return false;
        }
        boolean allSame = true;
        for (int i = 0; i < gram.length(); i++) {
            char c = gram.charAt(i);
            if (STOP_CHARS.indexOf(c) >= 0) {
                return false;
            }
            if (i > 0 && c != gram.charAt(0)) {
                allSame = false;
            }
        }
        return !allSame;
    }

    /** 按非中文字符切出连续中文片段（只保留 U+4E00~U+9FFF）。 */
    static List<String> chineseRuns(String text) {
        List<String> runs = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '\u4E00' && c <= '\u9FFF') {
                current.append(c);
            } else {
                if (current.length() >= MIN_N) {
                    runs.add(current.toString());
                }
                current.setLength(0);
            }
        }
        if (current.length() >= MIN_N) {
            runs.add(current.toString());
        }
        return runs;
    }

    /** 超长时按逗号截断（保证写入 VARCHAR(255) 不报错）。 */
    static String truncateByComma(String joined, int maxLength) {
        if (joined.length() <= maxLength) {
            return joined;
        }
        String cut = joined.substring(0, maxLength);
        int idx = cut.lastIndexOf(',');
        return idx > 0 ? cut.substring(0, idx) : cut;
    }
}
