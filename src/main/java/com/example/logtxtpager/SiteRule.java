package com.example.logtxtpager;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * W-Reader 风格书源规则。支持从单个对象或书源数组解析。
 * 覆盖正文抓取字段与搜索字段（HTML CSS 选择器 / JSON JsonPath 两种形态）。
 */
final class SiteRule {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    final String name;
    final String baseUrl;
    final String headerRaw;

    // 正文
    final String contentSelector;
    final String replaceRegex;

    // 搜索
    final boolean htmlSource;
    final String searchUrlRaw;
    final String listSelector;
    final String titleSelector;
    final String urlSelector;
    final String dataListRule;
    final String bookNameField;
    final String bookAuthorField;
    final String bookUrlField;

    // 目录（章节列表）
    final String chapterListSelector;
    final String chapterTitleSelector;
    final String chapterUrlSelector;

    private SiteRule(String name, String baseUrl, String headerRaw,
                     String contentSelector, String replaceRegex,
                     boolean htmlSource, String searchUrlRaw,
                     String listSelector, String titleSelector, String urlSelector,
                     String dataListRule,
                     String bookNameField, String bookAuthorField, String bookUrlField,
                     String chapterListSelector, String chapterTitleSelector, String chapterUrlSelector) {
        this.name = name;
        this.baseUrl = baseUrl;
        this.headerRaw = headerRaw;
        this.contentSelector = contentSelector;
        this.replaceRegex = replaceRegex;
        this.htmlSource = htmlSource;
        this.searchUrlRaw = searchUrlRaw;
        this.listSelector = listSelector;
        this.titleSelector = titleSelector;
        this.urlSelector = urlSelector;
        this.dataListRule = dataListRule;
        this.bookNameField = bookNameField;
        this.bookAuthorField = bookAuthorField;
        this.bookUrlField = bookUrlField;
        this.chapterListSelector = chapterListSelector;
        this.chapterTitleSelector = chapterTitleSelector;
        this.chapterUrlSelector = chapterUrlSelector;
    }

    /** 解析书源 JSON（数组或单对象）；解析失败返回空列表。 */
    static List<SiteRule> parseAll(String json) {
        List<SiteRule> result = new ArrayList<>();
        if (json == null || json.trim().isEmpty()) {
            return result;
        }
        try {
            JsonNode root = MAPPER.readTree(json);
            if (root.isArray()) {
                for (JsonNode node : root) {
                    result.add(fromNode(node));
                }
            } else {
                result.add(fromNode(root));
            }
        } catch (Exception ignored) {
            // 不是合法 JSON 时退化为正则单源提取（仅正文场景）
            SiteRule fallback = regexParse(json);
            if (fallback != null) {
                result.add(fallback);
            }
        }
        return result;
    }

    /** 取第一条书源，供正文抓取使用。 */
    static SiteRule parse(String json) {
        List<SiteRule> all = parseAll(json);
        return all.isEmpty() ? regexParse("") : all.get(0);
    }

    private static SiteRule fromNode(JsonNode n) {
        JsonNode chapter = n.path("chapterRules");
        JsonNode search = n.path("searchRules");
        JsonNode info = n.path("bookInfoRules");
        JsonNode catalog = n.path("listMainRules");

        String header = text(n, "header");
        if (header.isEmpty()) {
            // POST 型源的 header 可能内嵌在 search.url 对象里，endpoint 解析时再补
            header = "";
        }

        return new SiteRule(
                text(n, "name"),
                text(n, "baseUrl"),
                header,
                text(chapter, "contentElementName"),
                text(chapter, "replaceContentOriginalRegex"),
                n.path("hasHtml").asBoolean(true),
                text(search, "url"),
                text(search, "bookListElementName"),
                text(search, "bookListTitleElement"),
                text(search, "bookListUrlElement"),
                text(search, "dataBookListRule"),
                text(info, "bookNameField"),
                text(info, "bookAuthorField"),
                text(info, "bookUrlField"),
                text(catalog, "listMainElementName"),
                text(catalog, "titleElement"),
                text(catalog, "urlElement")
        );
    }

    private static String text(JsonNode node, String field) {
        JsonNode v = node.get(field);
        return v == null || v.isNull() ? "" : v.asText("");
    }

    /** 正则兜底：只提取正文相关字段。 */
    private static SiteRule regexParse(String json) {
        if (json == null || json.trim().isEmpty()) {
            return empty();
        }
        return new SiteRule(
                regex(json, "name"),
                regex(json, "baseUrl"),
                regex(json, "header"),
                regex(json, "contentElementName"),
                regex(json, "replaceContentOriginalRegex"),
                true, "", "", "", "", "", "", "", "", "", "", "");
    }

    private static SiteRule empty() {
        return new SiteRule("", "", "", "", "", true, "", "", "", "", "", "", "", "", "", "", "");
    }

    private static String regex(String json, String field) {
        Pattern p = Pattern.compile("\"" + Pattern.quote(field) + "\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
        Matcher m = p.matcher(json);
        return m.find() ? unescape(m.group(1)) : "";
    }

    private static String unescape(String s) {
        return s.replace("\\/", "/").replace("\\n", "\n").replace("\\\"", "\"");
    }

    /** 把 header 文本解析成请求头，兼容每行 Key: Value 或分号分隔。 */
    Map<String, String> headers() {
        Map<String, String> map = new LinkedHashMap<>();
        putHeaderLines(map, headerRaw);
        return map;
    }

    static void putHeaderLines(Map<String, String> map, String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return;
        }
        for (String part : raw.split("[\\r\\n;]+")) {
            int idx = part.indexOf(':');
            if (idx <= 0) {
                continue;
            }
            String key = part.substring(0, idx).trim();
            String value = part.substring(idx + 1).trim();
            if (!key.isEmpty() && !value.isEmpty()) {
                map.put(key, value);
            }
        }
    }

    /** 搜索请求端点：GET 字符串或 POST 表单对象（W-Reader 里可能是 Python dict 字符串）。 */
    Endpoint searchEndpoint(String keyword) {
        String encoded = urlEncode(keyword);
        String raw = searchUrlRaw == null ? "" : searchUrlRaw.trim();
        if (raw.startsWith("{")) {
            String url = extractQuoted(raw, "url");
            String method = extractQuoted(raw, "method");
            Map<String, String> body = extractStringMap(raw, "bodyParams");
            Map<String, String> hdr = extractStringMap(raw, "header");
            body.replaceAll((k, v) -> replaceKey(v, keyword));
            return new Endpoint(url, method.isEmpty() ? "POST" : method.toUpperCase(), body, hdr);
        }
        return new Endpoint(replaceKey(raw, encoded), "GET", Map.of(), Map.of());
    }

    private static String urlEncode(String s) {
        return java.net.URLEncoder.encode(s == null ? "" : s, java.nio.charset.StandardCharsets.UTF_8);
    }

    private static String replaceKey(String s, String keyword) {
        if (s == null) {
            return "";
        }
        return s.replace("${key}", keyword)
                .replace("${searchKey}", keyword)
                .replace("{key}", keyword);
    }

    private static String extractQuoted(String blob, String key) {
        Matcher m = Pattern.compile("['\"]" + Pattern.quote(key) + "['\"]\\s*:\\s*['\"]([^'\"]*)['\"]").matcher(blob);
        return m.find() ? m.group(1) : "";
    }

    /** 提取形如 bodyParams:{'k':'v',...} 的单层字符串 Map（兼容单/双引号、值里含 }）。 */
    private static Map<String, String> extractStringMap(String blob, String key) {
        Map<String, String> result = new LinkedHashMap<>();
        String block = extractBlock(blob, key);
        if (block == null) {
            return result;
        }
        Matcher kv = Pattern.compile("['\"]([^'\"]+)['\"]\\s*:\\s*['\"]([^'\"]*)['\"]").matcher(block);
        while (kv.find()) {
            result.put(kv.group(1), kv.group(2));
        }
        return result;
    }

    /**
     * 定位 key 后的第一个 '{'，按花括号配对（忽略引号内括号）取出完整块内容。
     * 避免值中出现 ${key} 的 '}' 导致非贪婪正则提前截断。
     */
    private static String extractBlock(String blob, String key) {
        Matcher km = Pattern.compile("['\"]?" + Pattern.quote(key) + "['\"]?\\s*:\\s*").matcher(blob);
        if (!km.find()) {
            return null;
        }
        int start = blob.indexOf('{', km.end());
        if (start < 0) {
            return null;
        }
        int depth = 0;
        boolean inStr = false;
        char quote = 0;
        for (int i = start; i < blob.length(); i++) {
            char ch = blob.charAt(i);
            if (inStr) {
                if (ch == quote && (i == 0 || blob.charAt(i - 1) != '\\')) {
                    inStr = false;
                }
                continue;
            }
            if (ch == '\'' || ch == '"') {
                inStr = true;
                quote = ch;
            } else if (ch == '{') {
                depth++;
            } else if (ch == '}') {
                depth--;
                if (depth == 0) {
                    return blob.substring(start + 1, i);
                }
            }
        }
        return null;
    }

    /** 搜索请求描述。 */
    static final class Endpoint {
        final String url;
        final String method;
        final Map<String, String> formParams;
        final Map<String, String> extraHeaders;

        Endpoint(String url, String method, Map<String, String> formParams,
                 Map<String, String> extraHeaders) {
            this.url = url;
            this.method = method;
            this.formParams = formParams;
            this.extraHeaders = extraHeaders;
        }
    }
}
