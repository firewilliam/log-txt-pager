package com.example.logtxtpager;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 章节正文内存缓存。
 *
 * <ul>
 *   <li>已完成章节放入 LRU（默认最多 {@value #MAX_DONE} 章），翻回看过的章秒开；</li>
 *   <li>抓取中的章节用 Future 合并：后台预取与用户手动打开同一章时只发一次请求；</li>
 *   <li>抓取失败会移除进行中标记，下次可重试，不缓存异常。</li>
 * </ul>
 *
 * 仅内存缓存，重启清空（历史进度仍由 {@link ReadingHistory} 持久化）。
 */
final class ChapterContentCache {

    private static final int MAX_DONE = 40;

    private static final ChapterContentCache INSTANCE = new ChapterContentCache();

    /** 已成功抓取的章节：url -> 正文行。访问顺序 LRU。 */
    private final Map<String, List<String>> done =
            Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, List<String>> eldest) {
                    return size() > MAX_DONE;
                }
            });

    /** 抓取中的章节：url -> Future，用于请求合并。 */
    private final Map<String, CompletableFuture<List<String>>> inflight =
            new java.util.concurrent.ConcurrentHashMap<>();

    private final ExecutorService pool = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "chapter-fetch");
        t.setDaemon(true);
        return t;
    });

    static ChapterContentCache getInstance() {
        return INSTANCE;
    }

    private ChapterContentCache() {
    }

    /** 命中已完成缓存则直接返回，否则返回 null（不触发请求）。 */
    List<String> getCached(String url) {
        if (url == null) {
            return null;
        }
        return done.get(url);
    }

    /** 章节抓取器，允许抛出受检异常。 */
    @FunctionalInterface
    interface Loader {
        List<String> load() throws Exception;
    }

    /**
     * 获取章节内容：优先已完成缓存，其次复用进行中的请求，否则用 loader 异步抓取。
     * 返回的 Future 绝不会包含“缓存命中”之外的阻塞，调用方可在后台线程 join。
     */
    CompletableFuture<List<String>> fetch(String url, Loader loader) {
        if (url == null || url.isEmpty()) {
            CompletableFuture<List<String>> failed = new CompletableFuture<>();
            failed.completeExceptionally(new IllegalArgumentException("章节 URL 为空"));
            return failed;
        }

        List<String> cached = done.get(url);
        if (cached != null) {
            return CompletableFuture.completedFuture(cached);
        }

        // 注意：whenComplete 必须挂在 computeIfAbsent 之外。
        // 若在 mappingFunction 内挂回调，已完成的 future 会在 ConcurrentHashMap
        // 桶锁内同步回调并再次操作该 map，触发 "Recursive update"。
        CompletableFuture<List<String>> future = inflight.computeIfAbsent(url, u ->
                CompletableFuture.supplyAsync(() -> {
                    try {
                        return loader.load();
                    } catch (Exception ex) {
                        throw new RuntimeException(ex);
                    }
                }, pool));

        future.whenComplete((lines, err) -> {
            if (err == null && lines != null && !lines.isEmpty()) {
                done.put(url, lines);
            }
            inflight.remove(url, future);
        });
        return future;
    }

    /** 后台预取但不等待结果；失败静默，用户真正打开时再提示/重试。 */
    void prefetch(String url, Loader loader) {
        if (url == null || url.isEmpty() || done.containsKey(url) || inflight.containsKey(url)) {
            return;
        }
        fetch(url, loader);
    }

    /** 换书时清空，避免不同书的章节占用内存（URL 不同，LRU 也会自然淘汰）。 */
    void clear() {
        done.clear();
        inflight.clear();
    }
}
