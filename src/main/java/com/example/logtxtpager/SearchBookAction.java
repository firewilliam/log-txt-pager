package com.example.logtxtpager;

import com.intellij.notification.NotificationGroupManager;
import com.intellij.notification.NotificationType;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.project.Project;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * 打开书源搜索弹窗：基于设置中的 W-Reader 书源 JSON 搜索书籍并复制链接。
 */
public class SearchBookAction extends AnAction {

    @Override
    public void actionPerformed(@NotNull AnActionEvent e) {
        Project project = e.getProject();
        if (project == null) {
            return;
        }

        String json = PagerSettings.getInstance().getState().siteRuleJson;
        List<SiteRule> rules = SiteRule.parseAll(json);
        if (rules.isEmpty()) {
            NotificationGroupManager.getInstance()
                    .getNotificationGroup("Log Txt Pager")
                    .createNotification("请先在 Settings → Tools → Log Txt Pager 粘贴书源规则 JSON（单个或数组）。",
                            NotificationType.WARNING)
                    .notify(project);
            return;
        }

        new SearchBookDialog(project, rules).show();
    }
}
