package com.example.logtxtpager;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 当前打开书籍的目录顺序与章节加载位置（内存态，重启后需重新搜书选章）。
 * 用于读完一章后按目录顺序加载下一章。
 */
final class ChapterNavigator {

    private static final ChapterNavigator INSTANCE = new ChapterNavigator();

    static ChapterNavigator getInstance() {
        return INSTANCE;
    }

    private List<Chapter> chapters = new ArrayList<>();
    private SiteRule rule;
    private String bookName = "";
    private int index = -1;

    /** 防止网络较慢时连续按翻页键触发多个章节请求。 */
    private final AtomicBoolean loading = new AtomicBoolean(false);

    private ChapterNavigator() {
    }

    /** 选章打开一本新书时重置目录与位置。 */
    synchronized void start(List<Chapter> all, int targetIndex, SiteRule siteRule, String name) {
        this.chapters = all == null ? new ArrayList<>() : new ArrayList<>(all);
        this.rule = siteRule;
        this.bookName = name == null ? "" : name;
        this.index = targetIndex;
    }

    /** 手动按 URL 抓单章时清空顺序，避免“下一章”串到上一本书。 */
    synchronized void clear() {
        this.chapters = new ArrayList<>();
        this.rule = null;
        this.bookName = "";
        this.index = -1;
    }

    synchronized boolean hasChapters() {
        return index >= 0 && !chapters.isEmpty();
    }

    synchronized boolean hasNext() {
        return index >= 0 && index + 1 < chapters.size();
    }

    synchronized int nextIndex() {
        return index + 1;
    }

    synchronized Chapter nextChapter() {
        int ni = index + 1;
        if (ni < 0 || ni >= chapters.size()) {
            return null;
        }
        return chapters.get(ni);
    }

    synchronized Chapter currentChapter() {
        if (index < 0 || index >= chapters.size()) {
            return null;
        }
        return chapters.get(index);
    }

    /** 目录快照（持久化用）。 */
    synchronized List<Chapter> getChapters() {
        return new ArrayList<>(chapters);
    }

    /** 当前章之后最多 n 章（用于预取），按顺序返回。 */
    synchronized List<Chapter> upcoming(int n) {
        List<Chapter> result = new ArrayList<>();
        if (n <= 0 || index < 0) {
            return result;
        }
        int from = index + 1;
        int to = Math.min(chapters.size(), from + n);
        for (int i = from; i < to; i++) {
            result.add(chapters.get(i));
        }
        return result;
    }

    synchronized String nextTitle() {
        Chapter c = nextChapter();
        return c == null ? "" : c.title;
    }

    synchronized int currentIndex() {
        return index;
    }

    synchronized int totalChapters() {
        return chapters.size();
    }

    synchronized String getBookName() {
        return bookName;
    }

    synchronized SiteRule getRule() {
        return rule;
    }

    /** 章节正文抓取并打印成功后，再把位置推进到目标下标；失败不推进，允许重试。 */
    synchronized void setIndex(int targetIndex) {
        if (targetIndex >= 0 && targetIndex < chapters.size()) {
            this.index = targetIndex;
        }
    }

    boolean beginLoading() {
        return loading.compareAndSet(false, true);
    }

    void endLoading() {
        loading.set(false);
    }

    boolean isLoading() {
        return loading.get();
    }
}
