package com.example.logtxtpager;

import com.intellij.execution.ui.ConsoleView;
import com.intellij.notification.NotificationGroupManager;
import com.intellij.notification.NotificationType;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * 按当前配置的章节 URL + W-Reader 书源规则抓取正文，缓存后在控制台打印第一页。
 * 后续翻页仍由 PrintNextPageAction 负责（读缓存，不重复请求）。
 */
public class FetchChapterAction extends AnAction {

    @Override
    public void actionPerformed(@NotNull AnActionEvent e) {
        Project project = e.getProject();
        if (project == null) {
            return;
        }

        PagerSettings.State state = PagerSettings.getInstance().getState();
        String url = state.chapterUrl == null ? "" : state.chapterUrl.trim();
        if (url.isEmpty()) {
            FetchChapterAction.this.notify(project, "未配置章节 URL，请在 Settings → Tools → Log Txt Pager 中填写。", NotificationType.ERROR);
            return;
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            FetchChapterAction.this.notify(project, "章节 URL 必须以 http:// 或 https:// 开头：" + url, NotificationType.ERROR);
            return;
        }

        final SiteRule rule = SiteRule.parse(state.siteRuleJson);
        final String charset = state.charset;
        final String extraRegex = state.cleanRegexLines;
        final int pageSize = Math.max(1, state.pageSize);

        new Task.Backgroundable(project, "抓取章节正文", true) {
            private List<String> fetched;
            private String error;

            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                indicator.setIndeterminate(true);
                indicator.setText("正在请求 " + url);
                try {
                    fetched = ChapterFetcher.fetchLines(url, rule, charset, extraRegex);
                } catch (Exception ex) {
                    error = ex.getMessage() == null ? ex.toString() : ex.getMessage();
                }
            }

            @Override
            public void onSuccess() {
                if (error != null) {
                    FetchChapterAction.this.notify(project, "抓取失败：" + error, NotificationType.ERROR);
                    return;
                }
                if (fetched == null || fetched.isEmpty()) {
                    FetchChapterAction.this.notify(project, "抓取结果为空。", NotificationType.WARNING);
                    return;
                }

                UrlPageBuffer buffer = UrlPageBuffer.getInstance();
                buffer.reset(fetched, url);
                ChapterNavigator.getInstance().clear();

                ConsoleView console = ConsoleLocator.findActive(project);
                if (console == null) {
                    FetchChapterAction.this.notify(project, "已抓取 " + fetched.size() + " 行，但未找到活动控制台；请点开服务控制台后按翻页快捷键。",
                            NotificationType.WARNING);
                    return;
                }

                UrlPageBuffer.Page first = buffer.nextPage(pageSize);
                if (first != null) {
                    PagePrinter.print(console, project, state, first.lines,
                            first.start, first.end, first.total, "UrlPager");
                }
            }
        }.queue();
    }

    private void notify(@NotNull Project project, @NotNull String message, @NotNull NotificationType type) {
        NotificationGroupManager.getInstance()
                .getNotificationGroup("Log Txt Pager")
                .createNotification(message, type)
                .notify(project);
    }
}
