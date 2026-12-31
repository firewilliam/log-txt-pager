package com.example.logtxtpager;

import com.intellij.execution.ui.ConsoleView;
import com.intellij.execution.ui.ConsoleViewContentType;
import com.intellij.openapi.project.Project;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 把一页文本套上格式模板并打印到控制台，附带行号区间标记。
 * 内容超过指定字数时按字符折行，每个折行段都单独套一次模板，
 * 因此续行同样带时间、级别等前缀；同一页共用一个时间戳。
 */
final class PagePrinter {

    private PagePrinter() {
    }

    static void print(ConsoleView console, Project project, PagerSettings.State state,
                      List<String> page, int start, int end, int total, String sourceLabel) {
        int wrapChars = state.wrapChars;
        LocalDateTime timestamp = LocalDateTime.now();

        StringBuilder sb = new StringBuilder();
        sb.append('\n').append('[').append(sourceLabel)
                .append(" 行 ").append(start + 1).append('-').append(end)
                .append('/').append(total).append("]\n");
        for (String line : page) {
            for (String chunk : wrapByChars(line, wrapChars)) {
                sb.append(TemplateFormatter.format(
                        state.formatTemplate, chunk, project, timestamp)).append('\n');
            }
        }
        console.print(sb.toString(), ConsoleViewContentType.NORMAL_OUTPUT);
    }

    /**
     * 按 Unicode 码点把一行切成每段最多 maxChars 个字。
     * maxChars &lt;= 0 时不折行；空行返回单个空串以保留段落间距。
     */
    static List<String> wrapByChars(String text, int maxChars) {
        if (text == null) {
            text = "";
        }
        if (maxChars <= 0 || text.isEmpty()) {
            List<String> single = new ArrayList<>(1);
            single.add(text);
            return single;
        }

        int[] codePoints = text.codePoints().toArray();
        List<String> result = new ArrayList<>();
        for (int i = 0; i < codePoints.length; i += maxChars) {
            int end = Math.min(i + maxChars, codePoints.length);
            StringBuilder chunk = new StringBuilder();
            for (int j = i; j < end; j++) {
                chunk.appendCodePoint(codePoints[j]);
            }
            result.add(chunk.toString());
        }
        return result;
    }
}
