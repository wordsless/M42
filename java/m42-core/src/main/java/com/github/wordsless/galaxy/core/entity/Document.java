package com.github.wordsless.galaxy.core.entity;

import java.util.Objects;

public class Document {

    private long id;
    private String title;
    private String content;

    public Document(long id, String title, String content) {
        this.id = id;
        this.title = title;
        this.content = content;
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }

    @Override
    public String toString() {
        return "%d %s %s".formatted(id, title, content);
    }

    public Document withId(long id) { this.id = id; return this; }
    public Document withTitle(String title) { this.title = title; return this; }
    public Document withContent(String content) { this.content = content; return this; }
}
