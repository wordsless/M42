package com.github.wordsless.galaxy.core.entity;

import java.util.List;

public class Query {

    private long sn;
    private String text;
    private float[] vector;
    private List<NER> NERs;
    private List<String> topics;

    public Query(String text) {
        this.text = text;
    }

    public long getSn() { return sn; }
    public void setSn(long sn) { this.sn = sn; }
    public String getText() { return text; }
    public void setText(String text) { this.text = text; }
    public float[] getVector() { return vector; }
    public void setVector(float[] vector) { this.vector = vector; }
    public List<NER> getNERs() { return NERs; }
    public void setNERs(List<NER> NERs) { this.NERs = NERs; }
    public List<String> getTopics() { return topics; }
    public void setTopics(List<String> topics) { this.topics = topics; }

    public Query withSn(long sn) { this.sn = sn; return this; }
    public Query withText(String text) { this.text = text; return this; }
    public Query withVector(float[] vector) { this.vector = vector; return this; }
    public Query withNERs(List<NER> NERs) { this.NERs = NERs; return this; }
    public Query withTopics(List<String> topics) { this.topics = topics; return this; }
}
