package com.example.logtxtpager;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 按 listMainRules 抓取书籍目录页并解析章节列表。
 * 第一版支持单页目录（不处理目录分页 nextListMainUrl）。阻塞 IO，需后台调用。
 */
final class ChapterCatalogClient {

    private static final String DEFAULT_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/124.0 Safari/537.36";

    private ChapterCatalogClient() {
    }

    static List<Chapter> fetchChapters(String catalogUrl, SiteRule rule, String charsetName) throws Exception {
        if (rule.chapterListSelector == null || rule.chapterListSelector.trim().isEmpty()) {
            throw new IllegalStateException("该书源缺少目录列表选择器 listMainElementName");
        }

        HttpResponse<byte[]> resp = httpGet(catalogUrl, rule.headers());
        byte[] body = HttpUtil.readBody(resp);
        Charset charset = HttpUtil.resolveCharset(resp, charsetName);
        String html = new String(body, charset);

        Document doc = Jsoup.parse(html, catalogUrl);
        List<Chapter> chapters = new ArrayList<>();
        for (Element item : doc.select(rule.chapterListSelector.trim())) {
            Element titleEl = first(item, rule.chapterTitleSelector);
            Element urlEl = first(item, rule.chapterUrlSelector);

            String title = titleEl != null ? titleEl.text().trim() : "";
            String url = "";
            if (urlEl != null) {
                url = urlEl.absUrl("href");
                if (url.isEmpty()) {
                    Element a = urlEl.tagName().equalsIgnoreCase("a") ? urlEl : urlEl.selectFirst("a[href]");
                    if (a != null) {
                        url = a.absUrl("href");
                    }
                }
            }
            if (!title.isEmpty() && !url.isEmpty()) {
                chapters.add(new Chapter(title, url));
            }
        }

        if (chapters.isEmpty()) {
            throw new IllegalStateException("目录解析为空，可能链接是相对路径、选择器不匹配，或该 URL 不是目录页");
        }
        return chapters;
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

    private static HttpResponse<byte[]> httpGet(String url, Map<String, String> headers) throws Exception {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.ALWAYS)
                .build();
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(15))
                .header("User-Agent", DEFAULT_UA)
                .header("Accept-Language", "zh-CN,zh;q=0.9");
        headers.forEach(builder::header);
        boolean hasEncoding = headers.keySet().stream()
                .anyMatch(k -> k != null && k.equalsIgnoreCase("Accept-Encoding"));
        if (!hasEncoding) {
            builder.header("Accept-Encoding", "gzip, deflate");
        }
        return client.send(builder.GET().build(), HttpResponse.BodyHandlers.ofByteArray());
    }
}
