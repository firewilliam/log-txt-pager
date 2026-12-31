package com.example.logtxtpager;

import com.intellij.openapi.diagnostic.Logger;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.TextNode;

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
import java.util.regex.Pattern;

/**
 * 按章节 URL + 书源正文规则抓取并解析出纯文本行。
 * 网络请求为阻塞 IO，必须在后台线程调用。
 */
final class ChapterFetcher {

    private static final Logger LOG = Logger.getInstance(ChapterFetcher.class);
    private static final String DEFAULT_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/124.0 Safari/537.36";

    private ChapterFetcher() {
    }

    static List<String> fetchLines(String url, SiteRule rule, String charsetName,
                                   String extraCleanRegex) throws Exception {
        HttpResponse<byte[]> resp = httpGet(url, rule.headers());
        byte[] body = HttpUtil.readBody(resp);
        Charset charset = HttpUtil.resolveCharset(resp, charsetName);
        String html = new String(body, charset);

        Document doc = Jsoup.parse(html, url);
        Element root = null;
        if (rule.contentSelector != null && !rule.contentSelector.trim().isEmpty()) {
            try {
                root = doc.selectFirst(rule.contentSelector.trim());
            } catch (Exception e) {
                LOG.warn("书源正文选择器非法，回退到 body: " + rule.contentSelector, e);
            }
        }
        if (root == null) {
            root = doc.body();
        }
        if (root == null) {
            throw new IllegalStateException("未解析到正文节点（选择器：" + rule.contentSelector + "）");
        }

        // 让块级标签和 <br> 在纯文本里产生换行
        for (Element br : root.select("br")) {
            br.replaceWith(new TextNode("\n"));
        }
        for (Element block : root.select("p,div,li,tr,h1,h2,h3,h4,h5,section,article")) {
            block.appendText("\n");
        }

        String text = root.wholeText();
        text = applyReplaceRule(text, rule.replaceRegex);
        text = applyExtraRegex(text, extraCleanRegex);

        List<String> lines = new ArrayList<>();
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.replace('\u00a0', ' ').trim();
            if (!line.isEmpty()) {
                lines.add(line);
            }
        }
        if (lines.isEmpty()) {
            throw new IllegalStateException("正文解析为空，可能选择器不对或页面需要登录/JS 渲染");
        }
        return lines;
    }

    private static HttpResponse<byte[]> httpGet(String url, Map<String, String> headers) throws Exception {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.ALWAYS)
                .build();

        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(15))
                .header("User-Agent", DEFAULT_UA)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "zh-CN,zh;q=0.9");
        for (Map.Entry<String, String> e : headers.entrySet()) {
            builder.header(e.getKey(), e.getValue());
        }
        boolean hasEncoding = headers.keySet().stream()
                .anyMatch(k -> k != null && k.equalsIgnoreCase("Accept-Encoding"));
        if (!hasEncoding) {
            builder.header("Accept-Encoding", "gzip, deflate");
        }

        return client.send(builder.GET().build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    /**
     * 应用书源自带的清洗规则。兼容常见写法（按行分隔多条）：
     * 纯正则            -> 删除所有匹配；
     * regex##replacement -> 替换为 replacement（replacement 可空）；
     * ##regex##replacement 同理。
     * 单条正则非法时跳过，不影响正文。
     */
    private static String applyReplaceRule(String text, String ruleRaw) {
        if (ruleRaw == null || ruleRaw.trim().isEmpty()) {
            return text;
        }
        String result = text;
        for (String entry : ruleRaw.split("[\\r\\n]+")) {
            String item = entry.trim();
            if (item.isEmpty()) {
                continue;
            }
            try {
                String regex;
                String replacement = "";
                if (item.contains("##")) {
                    String[] parts = item.split("##", -1);
                    int idx = item.startsWith("##") ? 1 : 0;
                    regex = parts.length > idx ? parts[idx] : "";
                    replacement = parts.length > idx + 1 ? parts[idx + 1] : "";
                } else {
                    regex = item;
                }
                if (!regex.isEmpty()) {
                    result = Pattern.compile(regex).matcher(result).replaceAll(replacement);
                }
            } catch (Exception e) {
                LOG.warn("跳过非法清洗规则: " + item, e);
            }
        }
        return result;
    }

    /** 设置页里每行一条“删除型”正则。 */
    private static String applyExtraRegex(String text, String regexLines) {
        if (regexLines == null || regexLines.trim().isEmpty()) {
            return text;
        }
        String result = text;
        for (String line : regexLines.split("[\\r\\n]+")) {
            String regex = line.trim();
            if (regex.isEmpty() || regex.startsWith("#")) {
                continue;
            }
            try {
                result = Pattern.compile(regex).matcher(result).replaceAll("");
            } catch (Exception e) {
                LOG.warn("跳过非法额外正则: " + regex, e);
            }
        }
        return result;
    }
}
