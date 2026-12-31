package com.example.logtxtpager;

import com.intellij.execution.ui.ConsoleView;
import com.intellij.execution.ui.ConsoleViewContentType;
import com.intellij.notification.NotificationGroupManager;
import com.intellij.notification.NotificationType;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.project.Project;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

/**
 * 快捷键触发：输出下一页内容到当前活动控制台。
 * TXT 模式读本地文件并按 offset 翻页；URL 模式翻内存中已抓取的章节缓存。
 */
public class PrintNextPageAction extends AnAction {

    @Override
    public void update(@NotNull AnActionEvent e) {
        Project project = e.getProject();
        boolean enabled = project != null && ConsoleLocator.findActive(project) != null;
        e.getPresentation().setEnabled(enabled);
    }

    @Override
    public void actionPerformed(@NotNull AnActionEvent e) {
        Project project = e.getProject();
        if (project == null) {
            return;
        }

        ConsoleView console = ConsoleLocator.findActive(project);
        if (console == null) {
            notify(project, "未找到活动的运行/调试控制台：请先在服务窗口点开某个服务的控制台标签页，再按快捷键。", NotificationType.WARNING);
            return;
        }

        PagerSettings.State state = PagerSettings.getInstance().getState();
        int pageSize = Math.max(1, state.pageSize);

        if ("URL".equalsIgnoreCase(state.sourceMode)) {
            printUrlPage(project, console, state, pageSize);
        } else {
            printTxtPage(project, console, state, pageSize);
        }
    }

    private void printUrlPage(Project project, ConsoleView console,
                              PagerSettings.State state, int pageSize) {
        UrlPageBuffer buffer = UrlPageBuffer.getInstance();
        if (!buffer.hasContent()) {
            // 重启后内存为空：若有上次阅读历史，自动抓回当前章并定位到原页码。
            if (ChapterOpenRunner.resume(project, console)) {
                return;
            }
            notify(project, "还没有抓取的网页内容：请先在设置里“搜索书籍并选章节”，或按 Ctrl+Shift+Alt+F 抓取当前章节 URL。",
                    NotificationType.INFORMATION);
            return;
        }

        // 已越过本章末尾：优先续拉下一章；没有下一章则回到本章开头循环。
        if (buffer.isAtEnd()) {
            if (ChapterOpenRunner.openNext(project, console)) {
                return;
            }
            buffer.rewind();
            UrlPageBuffer.Page first = buffer.nextPage(pageSize);
            if (first != null) {
                PagePrinter.print(console, project, state, first.lines,
                        first.start, first.end, first.total, "UrlPager");
                persistOffset();
            }
            boolean navHasChapters = ChapterNavigator.getInstance().hasChapters();
            notify(project, navHasChapters
                    ? "已是本书最后一章，回到本章开头。"
                    : "已到内容末尾，回到开头。", NotificationType.INFORMATION);
            return;
        }

        UrlPageBuffer.Page page = buffer.nextPage(pageSize);
        if (page == null) {
            notify(project, "网页内容为空，请重新抓取。", NotificationType.WARNING);
            return;
        }
        PagePrinter.print(console, project, state, page.lines,
                page.start, page.end, page.total, "UrlPager");
        persistOffset();

        if (page.last) {
            ChapterNavigator nav = ChapterNavigator.getInstance();
            if (nav.hasNext()) {
                console.print("\n—— 本章完，再按一次翻页快捷键加载下一章：《"
                        + nav.nextTitle() + "》 ——\n", ConsoleViewContentType.SYSTEM_OUTPUT);
            } else if (nav.hasChapters()) {
                console.print("\n—— 本书已到最后一章，再按一次回到本章开头 ——\n",
                        ConsoleViewContentType.SYSTEM_OUTPUT);
            }
        }
    }

    /** 把当前章与页偏移写入历史（仅在存在书籍目录上下文时）。 */
    private void persistOffset() {
        ChapterNavigator nav = ChapterNavigator.getInstance();
        if (nav.hasChapters()) {
            ReadingHistory.savePosition(nav.currentIndex(),
                    UrlPageBuffer.getInstance().getOffset());
        }
    }

    private void printTxtPage(Project project, ConsoleView console,
                              PagerSettings.State state, int pageSize) {
        String rawPath = state.txtPath == null ? "" : state.txtPath.trim();
        if (rawPath.isEmpty()) {
            notify(project, "未配置 txt 文件路径，请在 Settings → Tools → Log Txt Pager 中填写。", NotificationType.ERROR);
            return;
        }
        Path path = Paths.get(rawPath);
        if (!Files.exists(path)) {
            notify(project, "txt 文件不存在：" + path, NotificationType.ERROR);
            return;
        }

        List<String> lines;
        try {
            lines = Files.readAllLines(path, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            notify(project, "读取 txt 失败：" + ex.getMessage(), NotificationType.ERROR);
            return;
        }
        if (lines.isEmpty()) {
            notify(project, "txt 文件为空：" + path, NotificationType.WARNING);
            return;
        }

        int total = lines.size();
        int start = state.offset;
        if (start < 0 || start >= total) {
            start = 0;
        }
        int end = Math.min(start + pageSize, total);
        List<String> page = lines.subList(start, end);

        PagePrinter.print(console, project, state, page, start, end, total, "TxtPager");
        state.offset = (end >= total) ? 0 : end;
    }

    private void notify(@NotNull Project project, @NotNull String message, @NotNull NotificationType type) {
        NotificationGroupManager.getInstance()
                .getNotificationGroup("Log Txt Pager")
                .createNotification(message, type)
                .notify(project);
    }
}
