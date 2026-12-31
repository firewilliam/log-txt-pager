package com.example.logtxtpager;

import com.intellij.openapi.application.ApplicationManager;

import java.util.ArrayList;
import java.util.List;

/**
 * URL 抓取模式下的章节正文缓存与分页游标。
 * 一次抓取后缓存在内存，后续翻页直接读缓存，不重复发请求；重新抓取时重置。
 * 读到本章末尾后游标停在 total，再次调用 {@link #nextPage(int)} 返回 null，
 * 由翻页动作决定是加载下一章还是回到开头。
 */
public class UrlPageBuffer {

    private List<String> lines = new ArrayList<>();
    private int offset = 0;
    private String url = "";
    private String title = "";

    public static UrlPageBuffer getInstance() {
        return ApplicationManager.getApplication().getService(UrlPageBuffer.class);
    }

    public void reset(List<String> fetchedLines, String sourceUrl) {
        reset(fetchedLines, sourceUrl, "");
    }

    public void reset(List<String> fetchedLines, String sourceUrl, String chapterTitle) {
        this.lines = fetchedLines == null ? new ArrayList<>() : new ArrayList<>(fetchedLines);
        this.url = sourceUrl == null ? "" : sourceUrl;
        this.title = chapterTitle == null ? "" : chapterTitle;
        this.offset = 0;
    }

    public boolean hasContent() {
        return !lines.isEmpty();
    }

    public String getUrl() {
        return url;
    }

    public String getTitle() {
        return title;
    }

    /** 是否已读到本章末尾（最后一页已吐出，游标停在 total）。 */
    public boolean isAtEnd() {
        return !lines.isEmpty() && offset >= lines.size();
    }

    /** 回到本章开头，用于没有下一章时循环重读。 */
    public void rewind() {
        this.offset = 0;
    }

    /** 当前已读到的行偏移（下一页起始行）。 */
    public int getOffset() {
        return offset;
    }

    /** 恢复阅读进度时把游标定位到指定行；越界则夹到合法范围。 */
    public void seek(int targetOffset) {
        if (lines.isEmpty()) {
            this.offset = 0;
            return;
        }
        this.offset = Math.max(0, Math.min(targetOffset, lines.size()));
    }

    /**
     * 取下一页，返回 [start,end) 区间；读到末尾后游标停在 total，再取返回 null。
     * 返回 null 表示无内容或已经越过末尾。
     */
    public Page nextPage(int pageSize) {
        int total = lines.size();
        if (total == 0) {
            return null;
        }
        int size = Math.max(1, pageSize);
        int start = offset;
        if (start < 0 || start >= total) {
            return null;
        }
        int end = Math.min(start + size, total);
        List<String> page = new ArrayList<>(lines.subList(start, end));
        this.offset = end;
        return new Page(page, start, end, total, end >= total);
    }

    /** 一页数据及其在全文中的行号区间。 */
    public static class Page {
        public final List<String> lines;
        public final int start;
        public final int end;
        public final int total;
        /** 本页是否为本章最后一页。 */
        public final boolean last;

        Page(List<String> lines, int start, int end, int total, boolean last) {
            this.lines = lines;
            this.start = start;
            this.end = end;
            this.total = total;
            this.last = last;
        }
    }
}
