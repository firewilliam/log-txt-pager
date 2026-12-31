package com.example.logtxtpager;

import com.intellij.execution.ui.ConsoleView;
import com.intellij.notification.NotificationGroupManager;
import com.intellij.notification.NotificationType;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.project.Project;
import org.jetbrains.annotations.NotNull;

/**
 * 显式恢复上次阅读：重新抓取上次章节并定位到保存的页偏移。
 * 不设快捷键，从 Tools 菜单触发；直接按翻页键在无缓存时也会自动恢复。
 */
public class ResumeReadingAction extends AnAction {

    @Override
    public void update(@NotNull AnActionEvent e) {
        Project project = e.getProject();
        e.getPresentation().setEnabled(project != null && ConsoleLocator.findActive(project) != null);
    }

    @Override
    public void actionPerformed(@NotNull AnActionEvent e) {
        Project project = e.getProject();
        if (project == null) {
            return;
        }
        ConsoleView console = ConsoleLocator.findActive(project);
        if (console == null) {
            notify(project, "未找到活动控制台：请先在服务窗口点开某个服务的控制台标签页。",
                    NotificationType.WARNING);
            return;
        }
        boolean started = ChapterOpenRunner.resume(project, console);
        if (!started) {
            notify(project, "没有可恢复的阅读记录，请先在设置里“搜索书籍并选章节”。",
                    NotificationType.INFORMATION);
        }
    }

    private void notify(@NotNull Project project, @NotNull String message, @NotNull NotificationType type) {
        NotificationGroupManager.getInstance()
                .getNotificationGroup("Log Txt Pager")
                .createNotification(message, type)
                .notify(project);
    }
}
