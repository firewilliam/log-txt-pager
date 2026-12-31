package com.example.logtxtpager;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;

import java.net.http.HttpResponse;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/**
 * HTTP 响应解码工具：状态码校验、gzip/deflate 解压、字符集探测。
 * Java HttpClient 不会因为设置了 Accept-Encoding 就自动解压，需手动处理，
 * 否则压缩字节按文本解码会出现大量控制字符的“乱码”。
 */
final class HttpUtil {

    private static final Pattern CHARSET = Pattern.compile("charset=\\s*([A-Za-z0-9_\\-.:]+)");

    private HttpUtil() {
    }

    /** 用户未显式指定时，声明可接受的压缩方式（不声明 br，避免无 Brotli 解码器）。 */
    static void applyDefaultEncoding(Map<String, String> headers) {
        boolean hasEncoding = headers.keySet().stream()
                .anyMatch(k -> k != null && k.equalsIgnoreCase("Accept-Encoding"));
        if (!hasEncoding) {
            headers.put("Accept-Encoding", "gzip, deflate");
        }
    }

    /** 校验状态码并按 Content-Encoding 解压响应体。 */
    static byte[] readBody(HttpResponse<byte[]> resp) throws IOException {
        int status = resp.statusCode();
        if (status < 200 || status >= 300) {
            throw new IOException("HTTP " + status);
        }
        byte[] raw = resp.body();
        if (raw == null) {
            return new byte[0];
        }
        String encoding = resp.headers().firstValue("Content-Encoding")
                .orElse("").toLowerCase(Locale.ROOT);

        if (encoding.contains("gzip")) {
            return gunzip(raw);
        }
        if (encoding.contains("deflate")) {
            return inflateBoth(raw);
        }
        if (encoding.contains("br")) {
            throw new IOException("站点返回 Brotli(br) 压缩，当前内置解码器不支持；"
                    + "可在书源 header 中加 \"Accept-Encoding\":\"gzip\" 后重试");
        }
        return raw;
    }

    /** 字符集优先级：响应头 Content-Type 的 charset → 设置页指定值 → UTF-8。 */
    static Charset resolveCharset(HttpResponse<?> resp, String configuredName) {
        String contentType = resp.headers().firstValue("Content-Type").orElse("");
        Matcher m = CHARSET.matcher(contentType);
        if (m.find()) {
            try {
                return Charset.forName(m.group(1).trim());
            } catch (Exception ignored) {
                // 落到配置/默认
            }
        }
        if (configuredName != null && !configuredName.trim().isEmpty()) {
            try {
                return Charset.forName(configuredName.trim());
            } catch (Exception ignored) {
                // 落到 UTF-8
            }
        }
        return StandardCharsets.UTF_8;
    }

    private static byte[] gunzip(byte[] data) throws IOException {
        try (GZIPInputStream in = new GZIPInputStream(new java.io.ByteArrayInputStream(data));
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            in.transferTo(out);
            return out.toByteArray();
        } catch (IOException e) {
            // 个别服务器声称 gzip 但实际未压缩，原样返回兜底
            return data;
        }
    }

    /** deflate 有 zlib 包装与裸 deflate 两种实现，先按标准 zlib 解，失败再按裸流解。 */
    private static byte[] inflateBoth(byte[] data) throws IOException {
        try {
            return inflate(data, false);
        } catch (IOException zlibError) {
            try {
                return inflate(data, true);
            } catch (IOException rawError) {
                throw zlibError;
            }
        }
    }

    private static byte[] inflate(byte[] data, boolean raw) throws IOException {
        Inflater inflater = new Inflater(raw);
        try (InflaterInputStream in = new InflaterInputStream(
                new java.io.ByteArrayInputStream(data), inflater);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            in.transferTo(out);
            return out.toByteArray();
        } finally {
            inflater.end();
        }
    }
}
