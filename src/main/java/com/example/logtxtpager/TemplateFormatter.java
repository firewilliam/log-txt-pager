package com.example.logtxtpager;

import com.intellij.openapi.project.Project;

import java.lang.management.ManagementFactory;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 按格式模板把一行文本套上占位符。
 * 支持：${date} ${level} ${processId} ${separator} ${projectName} ${package} ${content}。
 */
final class TemplateFormatter {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([a-zA-Z]+)}");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private TemplateFormatter() {
    }

    static String format(String template, String content, Project project) {
        return format(template, content, project, LocalDateTime.now());
    }

    /**
     * 用指定时间渲染，便于同一原始行折出的多个续行共享完全相同的前缀。
     */
    static String format(String template, String content, Project project, LocalDateTime time) {
        if (template == null || template.isEmpty()) {
            return content;
        }
        Map<String, String> vars = Map.of(
                "date", time.format(DATE_FMT),
                "level", "INFO",
                "processId", processId(),
                "separator", "|",
                "projectName", project == null ? "" : project.getName(),
                "package", "",
                "content", content
        );

        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            String key = matcher.group(1);
            String value = vars.getOrDefault(key, matcher.group(0));
            matcher.appendReplacement(sb, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private static String processId() {
        String name = ManagementFactory.getRuntimeMXBean().getName();
        int at = name.indexOf('@');
        return at > 0 ? name.substring(0, at) : name;
    }
}
