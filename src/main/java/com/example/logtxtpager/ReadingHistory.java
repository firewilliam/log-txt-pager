package com.example.logtxtpager;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;

/**
 * 阅读进度持久化：书名、目录 JSON、当前章节下标、页偏移、所用书源名。
 * 正文不持久化（可能很长），恢复时按章节 URL 重新抓取并定位到偏移。
 */
final class ReadingHistory {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private ReadingHistory() {
    }

    /** 选章打开一本书时保存目录与书源（章节下标/偏移随后由 savePosition 更新）。 */
    static void saveBookContext(String bookName, List<Chapter> chapters, SiteRule rule) {
        PagerSettings.State s = PagerSettings.getInstance().getState();
        s.lastBookName = bookName == null ? "" : bookName;
        s.lastSourceName = rule != null && rule.name != null ? rule.name : "";
        try {
            s.lastChaptersJson = MAPPER.writeValueAsString(
                    chapters == null ? new ArrayList<>() : chapters);
        } catch (Exception e) {
            s.lastChaptersJson = "";
        }
    }

    /** 章节切换或翻页后保存位置。 */
    static void savePosition(int chapterIndex, int offset) {
        PagerSettings.State s = PagerSettings.getInstance().getState();
        if (chapterIndex >= 0) {
            s.lastChapterIndex = chapterIndex;
        }
        if (offset >= 0) {
            s.lastChapterOffset = offset;
        }
    }

    static boolean hasHistory() {
        PagerSettings.State s = PagerSettings.getInstance().getState();
        return s.lastChaptersJson != null && !s.lastChaptersJson.trim().isEmpty()
                && s.lastChapterIndex >= 0;
    }

    /**
     * 把持久化的目录与书源灌回 {@link ChapterNavigator}。
     *
     * @return 上次读到的章节；历史缺失、损坏或书源不存在时返回 null。
     */
    static Chapter restoreIntoNavigator() {
        PagerSettings.State s = PagerSettings.getInstance().getState();
        if (s.lastChaptersJson == null || s.lastChaptersJson.trim().isEmpty()) {
            return null;
        }

        List<Chapter> chapters;
        try {
            chapters = MAPPER.readValue(s.lastChaptersJson, new TypeReference<List<Chapter>>() {
            });
        } catch (Exception e) {
            return null;
        }
        if (chapters == null || chapters.isEmpty()) {
            return null;
        }

        int index = s.lastChapterIndex;
        if (index < 0 || index >= chapters.size()) {
            index = 0;
        }

        List<SiteRule> rules = SiteRule.parseAll(s.siteRuleJson);
        if (rules.isEmpty()) {
            return null;
        }
        SiteRule rule = matchRule(rules, s.lastSourceName);

        ChapterNavigator.getInstance().start(chapters, index, rule, s.lastBookName);
        return chapters.get(index);
    }

    /** 优先按名称匹配书源；匹配不到取第一条（书源数组被编辑时的兜底）。 */
    private static SiteRule matchRule(List<SiteRule> rules, String sourceName) {
        if (sourceName != null && !sourceName.trim().isEmpty()) {
            for (SiteRule r : rules) {
                if (sourceName.equals(r.name)) {
                    return r;
                }
            }
        }
        return rules.get(0);
    }
}
