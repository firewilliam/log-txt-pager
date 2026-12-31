package com.example.logtxtpager;

/** 搜索结果中的一本书。 */
final class BookResult {
    final String name;
    final String author;
    final String url;
    final String sourceName;

    BookResult(String name, String author, String url, String sourceName) {
        this.name = name;
        this.author = author;
        this.url = url;
        this.sourceName = sourceName;
    }

    @Override
    public String toString() {
        if (author != null && !author.isEmpty()) {
            return name + "  —  " + author;
        }
        return name;
    }
}
