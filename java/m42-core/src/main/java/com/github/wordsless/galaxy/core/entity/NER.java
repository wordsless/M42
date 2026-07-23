package com.github.wordsless.galaxy.core.entity;

public class NER {

    private String text;
    private String entity;
    private int start;
    private int end;

    public NER(String text, String entity, int start, int end) {
        this.text = text;
        this.entity = entity;
        this.start = start;
        this.end = end;
    }

    public String getText() { return text; }
    public void setText(String text) { this.text = text; }
    public String getEntity() { return entity; }
    public void setEntity(String entity) { this.entity = entity; }
    public int getStart() { return start; }
    public void setStart(int start) { this.start = start; }
    public int getEnd() { return end; }
    public void setEnd(int end) { this.end = end; }

    public NER withText(String text) { this.text = text; return this; }
    public NER withEntity(String entity) { this.entity = entity; return this; }
    public NER withStart(int start) { this.start = start; return this; }
    public NER withEnd(int end) { this.end = end; return this; }
}
