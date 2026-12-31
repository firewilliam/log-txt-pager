package com.example.logtxtpager;

import com.intellij.execution.ui.ConsoleView;
import com.intellij.notification.NotificationGroupManager;
import com.intellij.notification.NotificationType;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.concurrent.CompletionException;

/**
 * 章节抓取编排：后台抓正文 → 写入分页缓存 → 切到 URL 来源 → 打印第一页（或恢复到指定偏移）。
 * 支持选章打开、末尾续章、重启后恢复上次阅读。
 */
final class ChapterOpenRunner {

    private ChapterOpenRunner() {
    }

    /** 选章弹窗入口：登记整本书目录与当前位置，保存历史，然后抓取选中章。 */
    static void open(@Nullable Project project, List<Chapter> chapters, int index,
                     SiteRule rule, @Nullable String bookName) {
        if (chapters == null || index < 0 || index >= chapters.size()) {
            notify(project, "章节下标无效，无法打开。", NotificationType.WARNING);
            return;
        }
        ChapterNavigator nav = ChapterNavigator.getInstance();
        nav.start(chapters, index, rule, bookName);
        ChapterContentCache.getInstance().clear();
        ReadingHistory.saveBookContext(bookName, chapters, rule);
        loadInto(project, null, chapters.get(index), rule, index, 0);
    }

    /**
     * 翻页到末尾后调用：若存在下一章则抓取并打印到当前活动控制台。
     *
     * @return true 表示已发起（或正在加载）下一章；false 表示没有下一章/没有书源上下文。
     */
    static boolean openNext(@Nullable Project project, @Nullable ConsoleView console) {
        ChapterNavigator nav = ChapterNavigator.getInstance();
        if (!nav.hasNext()) {
            return false;
        }
        if (nav.isLoading()) {
            notify(project, "正在加载下一章，请稍候...", NotificationType.INFORMATION);
            return true;
        }
        int targetIndex = nav.nextIndex();
        Chapter next = nav.nextChapter();
        SiteRule rule = nav.getRule();
        if (next == null || rule == null) {
            return false;
        }
        loadInto(project, console, next, rule, targetIndex, 0);
        return true;
    }

    /**
     * 重启后恢复：把上次章节重新抓回并定位到保存的页偏移。
     *
     * @return true 表示存在历史并已发起抓取；false 表示没有可恢复的阅读记录。
     */
    static boolean resume(@Nullable Project project, @Nullable ConsoleView console) {
        ChapterNavigator nav = ChapterNavigator.getInstance();
        if (nav.isLoading()) {
            notify(project, "正在加载章节，请稍候...", NotificationType.INFORMATION);
            return true;
        }

        Chapter chapter = nav.currentChapter();
        int index = nav.currentIndex();
        SiteRule rule = nav.getRule();
        int offset = PagerSettings.getInstance().getState().lastChapterOffset;

        if (chapter == null || rule == null) {
            Chapter restored = ReadingHistory.restoreIntoNavigator();
            if (restored == null) {
                return false;
            }
            nav = ChapterNavigator.getInstance();
            chapter = restored;
            index = nav.currentIndex();
            rule = nav.getRule();
        }
        if (chapter == null || rule == null) {
            return false;
        }
        loadInto(project, console, chapter, rule, index, Math.max(0, offset));
        return true;
    }

    private static void loadInto(@Nullable Project project, @Nullable ConsoleView preferredConsole,
                                 Chapter chapter, SiteRule rule, int targetIndex, int initialOffset) {
        PagerSettings.State state = PagerSettings.getInstance().getState();
        String charset = state.charset;
        String extraRegex = state.cleanRegexLines;
        int pageSize = Math.max(1, state.pageSize);
        ChapterNavigator nav = ChapterNavigator.getInstance();

        if (!nav.beginLoading()) {
            notify(project, "正在加载章节，请稍候...", NotificationType.INFORMATION);
            return;
        }

        new Task.Backgroundable(project, "抓取章节正文", true) {
            private List<String> lines;
            private String error;

            @Override
            public void run(ProgressIndicator indicator) {
                indicator.setIndeterminate(true);
                indicator.setText("正在抓取 " + chapter.title);
                try {
                    // 命中预取缓存时立即返回；同一章的预取/手动请求合并为同一个 Future。
                    lines = ChapterContentCache.getInstance()
                            .fetch(chapter.url,
                                    () -> ChapterFetcher.fetchLines(
                                            chapter.url, rule, charset, extraRegex))
                            .join();
                } catch (CompletionException ex) {
                    Throwable cause = ex.getCause();
                    error = cause == null ? ex.toString()
                            : (cause.getMessage() == null ? cause.toString() : cause.getMessage());
                } catch (Exception ex) {
                    error = ex.getMessage() == null ? ex.toString() : ex.getMessage();
                }
            }

            @Override
            public void onSuccess() {
                nav.endLoading();
                if (error != null) {
                    ChapterOpenRunner.notify(project, "章节抓取失败：" + error, NotificationType.ERROR);
                    return;
                }
                if (lines == null || lines.isEmpty()) {
                    ChapterOpenRunner.notify(project, "章节正文为空：" + chapter.title, NotificationType.WARNING);
                    return;
                }

                UrlPageBuffer buffer = UrlPageBuffer.getInstance();
                buffer.reset(lines, chapter.url, chapter.title);
                if (initialOffset > 0) {
                    buffer.seek(initialOffset);
                }
                state.sourceMode = "URL";
                nav.setIndex(targetIndex);
                schedulePrefetch(rule, charset, extraRegex);

                ConsoleView console = preferredConsole;
                Project consoleProject = project;
                if (console == null) {
                    IdeConsoles.Target target = IdeConsoles.findFirst();
                    if (target != null) {
                        console = target.console;
                        consoleProject = target.project;
                    }
                }

                if (console == null) {
                    ReadingHistory.savePosition(targetIndex, buffer.getOffset());
                    ChapterOpenRunner.notify(project,
                            "已抓取《" + chapter.title + "》共 " + lines.size()
                                    + " 行，但没找到运行控制台。请点开服务控制台后按翻页快捷键。",
                            NotificationType.WARNING);
                    return;
                }

                UrlPageBuffer.Page page = buffer.nextPage(pageSize);
                if (page != null) {
                    PagePrinter.print(console, consoleProject, state, page.lines,
                            page.start, page.end, page.total, "UrlPager");
                    ReadingHistory.savePosition(targetIndex, buffer.getOffset());
                    String suffix = nav.hasNext()
                            ? " 读到末页后再按翻页键可继续加载下一章。"
                            : " 已是本书最后一章。";
                    ChapterOpenRunner.notify(consoleProject,
                            "已加载《" + chapter.title + "》共 " + lines.size() + " 行。" + suffix,
                            NotificationType.INFORMATION);
                } else {
                    // 恢复时偏移已在章末：不重复打印，提示再按一次续下一章。
                    ReadingHistory.savePosition(targetIndex, lines.size());
                    String tail = nav.hasNext()
                            ? "上次已读到《" + chapter.title + "》末尾，再按翻页键加载下一章。"
                            : "《" + chapter.title + "》是本书最后一章，再按翻页键回到开头。";
                    ChapterOpenRunner.notify(consoleProject, tail, NotificationType.INFORMATION);
                }
            }

            @Override
            public void onThrowable(Throwable error) {
                nav.endLoading();
                ChapterOpenRunner.notify(project,
                        "章节抓取异常：" + error.getMessage(), NotificationType.ERROR);
            }
        }.queue();
    }

    /** 后台预取当前位置之后的 N 章；不打印、不推进进度，失败静默。 */
    private static void schedulePrefetch(SiteRule rule, String charset, String extraRegex) {
        int count = PagerSettings.getInstance().getState().prefetchChapters;
        if (count <= 0 || rule == null) {
            return;
        }
        ChapterNavigator nav = ChapterNavigator.getInstance();
        ChapterContentCache cache = ChapterContentCache.getInstance();
        for (Chapter ch : nav.upcoming(count)) {
            final String url = ch.url;
            cache.prefetch(url, () -> ChapterFetcher.fetchLines(url, rule, charset, extraRegex));
        }
    }

    private static void notify(@Nullable Project project, String msg, NotificationType type) {
        Project p = project != null ? project : IdeConsoles.anyProject();
        if (p == null) {
            return;
        }
        NotificationGroupManager.getInstance()
                .getNotificationGroup("Log Txt Pager")
                .createNotification(msg, type)
                .notify(p);
    }
}
