package com.example.logtxtpager;

import com.intellij.execution.ui.ConsoleView;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowManager;
import com.intellij.ui.content.Content;
import com.intellij.ui.content.ContentManager;
import org.jetbrains.annotations.Nullable;

import java.awt.Component;
import java.awt.Container;

/**
 * 在 Run / Debug / Services（Run Dashboard）工具窗口里定位当前可用的控制台（ConsoleView）。
 * 优先取当前选中的标签页；找不到时再遍历该窗口其它标签，最后兜底遍历全部工具窗口。
 *
 * 说明：平台没有“正在输出日志的进程”这一现成标记，这里以“当前选中标签”
 * 作为“当前控制台”的判断依据。
 */
final class ConsoleLocator {

    /** 运行控制台可能出现的工具窗口 id（不同 IDEA 版本命名不同）。 */
    private static final String[] KNOWN_IDS = {"Services", "Run Dashboard", "Run", "Debug"};

    private ConsoleLocator() {
    }

    @Nullable
    static ConsoleView findActive(@Nullable Project project) {
        if (project == null) {
            return null;
        }
        ToolWindowManager manager = ToolWindowManager.getInstance(project);

        // 1. 先按已知的运行窗口 id 找
        for (String id : KNOWN_IDS) {
            ToolWindow toolWindow = manager.getToolWindow(id);
            if (toolWindow != null) {
                ConsoleView view = search(toolWindow);
                if (view != null) {
                    return view;
                }
            }
        }

        // 2. 兜底：遍历当前项目所有工具窗口
        String[] ids = manager.getToolWindowIds();
        if (ids != null) {
            for (String id : ids) {
                ToolWindow toolWindow = manager.getToolWindow(id);
                if (toolWindow == null) {
                    continue;
                }
                ConsoleView view = search(toolWindow);
                if (view != null) {
                    return view;
                }
            }
        }
        return null;
    }

    @Nullable
    private static ConsoleView search(ToolWindow toolWindow) {
        ContentManager contentManager = toolWindow.getContentManager();

        // 优先当前选中的标签页
        Content selected = contentManager.getSelectedContent();
        if (selected != null) {
            ConsoleView view = findConsole(selected.getComponent());
            if (view != null) {
                return view;
            }
        }

        // 兜底：遍历该窗口所有标签页
        for (Content content : contentManager.getContents()) {
            ConsoleView view = findConsole(content.getComponent());
            if (view != null) {
                return view;
            }
        }
        return null;
    }

    @Nullable
    private static ConsoleView findConsole(@Nullable Component component) {
        if (component instanceof ConsoleView) {
            return (ConsoleView) component;
        }
        if (component instanceof Container) {
            for (Component child : ((Container) component).getComponents()) {
                ConsoleView view = findConsole(child);
                if (view != null) {
                    return view;
                }
            }
        }
        return null;
    }
}
