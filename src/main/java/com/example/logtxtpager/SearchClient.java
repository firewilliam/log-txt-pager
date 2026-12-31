package com.example.logtxtpager;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 按书源搜索规则发请求并解析书籍列表。
 * 支持 HTML（GET/POST + CSS 选择器）与 JSON 接口（简单 JsonPath + 字段映射）。
 * 阻塞 IO，必须在后台线程调用。
 */
final class SearchClient {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String DEFAULT_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/124.0 Safari/537.36";

    private SearchClient() {
    }

    static List<BookResult> search(SiteRule rule, String keyword, String charsetName) throws Exception {
        SiteRule.Endpoint ep = rule.searchEndpoint(keyword);
        if (ep.url == null || ep.url.isEmpty()) {
            throw new IllegalStateException("书源缺少搜索 URL");
        }

        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("User-Agent", DEFAULT_UA);
        headers.put("Accept-Language", "zh-CN,zh;q=0.9");
        rule.headers().forEach(headers::put);
        ep.extraHeaders.forEach(headers::put);
        HttpUtil.applyDefaultEncoding(headers);

        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.ALWAYS)
                .build();

        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(ep.url))
                .timeout(Duration.ofSeconds(15));
        headers.forEach(builder::header);

        HttpResponse<byte[]> resp;
        if ("POST".equals(ep.method)) {
            String form = buildForm(ep.formParams);
            builder.header("Content-Type", "application/x-www-form-urlencoded");
            builder.POST(HttpRequest.BodyPublishers.ofString(form, StandardCharsets.UTF_8));
            resp = client.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
        } else {
            builder.GET();
            resp = client.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
        }

        byte[] bodyBytes = HttpUtil.readBody(resp);
        Charset charset = HttpUtil.resolveCharset(resp, charsetName);
        String body = new String(bodyBytes, charset);
        String finalUrl = resp.uri().toString();
        String sourceName = rule.name == null || rule.name.isEmpty() ? rule.baseUrl : rule.name;

        if (!rule.htmlSource || (!rule.dataListRule.isEmpty() && rule.listSelector.isEmpty())) {
            return parseJson(body, rule, finalUrl, sourceName);
        }
        return parseHtml(body, rule, finalUrl, sourceName);
    }

    private static String buildForm(Map<String, String> params) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : params.entrySet()) {
            if (sb.length() > 0) {
                sb.append('&');
            }
            sb.append(URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8))
                    .append('=')
                    .append(URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8));
        }
        return sb.toString();
    }

    private static List<BookResult> parseHtml(String html, SiteRule rule,
                                             String baseUrl, String sourceName) {
        if (rule.listSelector == null || rule.listSelector.trim().isEmpty()) {
            throw new IllegalStateException("该 HTML 书源缺少列表选择器 bookListElementName");
        }
        Document doc = Jsoup.parse(html, baseUrl);
        List<BookResult> result = new ArrayList<>();

        for (Element item : doc.select(rule.listSelector.trim())) {
            String name = "";
            String url = "";

            Element titleEl = first(item, rule.titleSelector);
            if (titleEl != null) {
                name = titleEl.text().trim();
            }
            Element urlEl = first(item, rule.urlSelector);
            if (urlEl != null) {
                url = urlEl.absUrl("href");
                if (url.isEmpty()) {
                    Element a = urlEl.tagName().equalsIgnoreCase("a") ? urlEl : urlEl.selectFirst("a[href]");
                    if (a != null) {
                        url = a.absUrl("href");
                    }
                }
            }
            if (!name.isEmpty()) {
                result.add(new BookResult(name, "", url, sourceName));
            }
        }
        return result;
    }

    private static Element first(Element parent, String selector) {
        if (selector == null || selector.trim().isEmpty()) {
            return parent.selectFirst("a");
        }
        try {
            return parent.selectFirst(selector.trim());
        } catch (Exception e) {
            return null;
        }
    }

    private static List<BookResult> parseJson(String body, SiteRule rule,
                                              String baseUrl, String sourceName) throws Exception {
        JsonNode root = MAPPER.readTree(body);
        List<JsonNode> items = evalListPath(root, rule.dataListRule);
        List<BookResult> result = new ArrayList<>();

        for (JsonNode item : items) {
            String name = fieldText(item, rule.bookNameField, "name", "title", "bookName");
            String author = fieldText(item, rule.bookAuthorField, "author", "bookAuthor");
            String url = fieldText(item, rule.bookUrlField, "bookUrl", "url", "link", "href");
            url = resolve(baseUrl, rule.baseUrl, url);
            if (!name.isEmpty()) {
                result.add(new BookResult(name, author, url, sourceName));
            }
        }
        return result;
    }

    private static String fieldText(JsonNode node, String configured, String... fallbacks) {
        if (configured != null && !configured.isEmpty()) {
            JsonNode v = node.get(configured);
            if (v != null && !v.isNull()) {
                return v.asText("").trim();
            }
        }
        for (String f : fallbacks) {
            JsonNode v = node.get(f);
            if (v != null && !v.isNull()) {
                return v.asText("").trim();
            }
        }
        return "";
    }

    /** 极简 JsonPath：支持 $.a.b[*] / $[*] 这类点路径与数组通配。 */
    private static List<JsonNode> evalListPath(JsonNode root, String path) {
        List<JsonNode> nodes = new ArrayList<>();
        nodes.add(root);
        if (path == null || path.trim().isEmpty()) {
            return nodes;
        }
        String p = path.trim();
        if (p.startsWith("$.")) {
            p = p.substring(2);
        } else if (p.startsWith("$")) {
            p = p.substring(1);
        }
        if (p.isEmpty()) {
            return nodes;
        }

        for (String token : p.split("\\.")) {
            boolean wildcard = token.endsWith("[*]") || token.equals("[*]");
            String field = token.replace("[*]", "").trim();
            List<JsonNode> next = new ArrayList<>();
            for (JsonNode cur : nodes) {
                if (cur == null) {
                    continue;
                }
                JsonNode child = field.isEmpty() ? cur : cur.get(field);
                if (child == null || child.isNull()) {
                    continue;
                }
                if (wildcard && child.isArray()) {
                    child.forEach(next::add);
                } else {
                    next.add(child);
                }
            }
            nodes = next;
        }

        List<JsonNode> result = new ArrayList<>();
        for (JsonNode n : nodes) {
            if (n.isArray()) {
                n.forEach(result::add);
            } else {
                result.add(n);
            }
        }
        return result;
    }

    private static String resolve(String requestUrl, String baseUrl, String href) {
        if (href == null || href.isEmpty()) {
            return "";
        }
        if (href.startsWith("http://") || href.startsWith("https://")) {
            return href;
        }
        String base = (baseUrl != null && !baseUrl.isEmpty()) ? baseUrl : requestUrl;
        try {
            return URI.create(base).resolve(href).toString();
        } catch (Exception e) {
            return href;
        }
    }
}
