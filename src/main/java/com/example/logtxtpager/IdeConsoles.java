package com.example.logtxtpager;

import com.intellij.execution.ui.ConsoleView;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.project.ProjectManager;

/**
 * 设置页入口没有绑定具体 Project，这里在所有打开的 IDE 窗口里
 * 找第一个存在活动运行控制台的窗口。
 */
final class IdeConsoles {

    private IdeConsoles() {
    }

    static Target findFirst() {
        for (Project p : ProjectManager.getInstance().getOpenProjects()) {
            if (p == null || p.isDisposed()) {
                continue;
            }
            ConsoleView console = ConsoleLocator.findActive(p);
            if (console != null) {
                return new Target(p, console);
            }
        }
        return null;
    }

    static Project anyProject() {
        Project[] projects = ProjectManager.getInstance().getOpenProjects();
        for (Project p : projects) {
            if (p != null && !p.isDisposed()) {
                return p;
            }
        }
        return null;
    }

    static final class Target {
        final Project project;
        final ConsoleView console;

        Target(Project project, ConsoleView console) {
            this.project = project;
            this.console = console;
        }
    }
}
