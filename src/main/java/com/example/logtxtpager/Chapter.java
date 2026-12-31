package com.example.logtxtpager;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

/** 目录中的一个章节。 */
final class Chapter {
    @JsonProperty("title")
    final String title;
    @JsonProperty("url")
    final String url;

    @JsonCreator
    public Chapter(@JsonProperty("title") String title, @JsonProperty("url") String url) {
        this.title = title;
        this.url = url;
    }

    @Override
    public String toString() {
        return title;
    }
}
