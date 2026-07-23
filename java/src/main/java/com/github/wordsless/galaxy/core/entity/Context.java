package com.github.wordsless.galaxy.core.entity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class Context {

    public enum ConversationType {
        NORMAL, SUMMARY
    }

    public static class Conversation {

        private long timestamp;
        private String role;
        private String content;
        private ConversationType type;

        public long getTimestamp() { return timestamp; }
        public void setTimestamp(long timestamp) { this.timestamp = timestamp; }
        public String getRole() { return role; }
        public void setRole(String role) { this.role = role; }
        public String getContent() { return content; }
        public void setContent(String content) { this.content = content; }
        public ConversationType getType() { return type; }
        public void setType(ConversationType type) { this.type = type; }

        public Conversation withTimestamp(long timestamp) { this.timestamp = timestamp; return this; }
        public Conversation withRole(String role) { this.role = role; return this; }
        public Conversation withContent(String content) { this.content = content; return this; }
        public Conversation withType(ConversationType type) { this.type = type; return this; }
    }

    private Query rawQuery;
    private Query rewrittenQuery;
    private List<Conversation> conversations;
    private Map<Query, List<Document>> references;

    public Context() {
        conversations = new ArrayList<>();
        references = new HashMap<>();
    }

    public Query getRawQuery() { return rawQuery; }
    public void setRawQuery(Query rawQuery) { this.rawQuery = rawQuery; }
    public Query getRewrittenQuery() { return rewrittenQuery; }
    public void setRewrittenQuery(Query rewrittenQuery) { this.rewrittenQuery = rewrittenQuery; }
    public List<Conversation> getConversations() { return conversations; }
    public void setConversations(List<Conversation> conversations) { this.conversations = conversations; }
    public Map<Query, List<Document>> getReferences() { return references; }
    public void setReferences(Map<Query, List<Document>> references) { this.references = references; }

    public Context withRawQuery(Query rawQuery) { this.rawQuery = rawQuery; return this; }
    public Context withRewrittenQuery(Query rewrittenQuery) { this.rewrittenQuery = rewrittenQuery; return this; }
    public Context withConversations(List<Conversation> conversations) { this.conversations = conversations; return this; }
    public Context withReferences(Map<Query, List<Document>> references) { this.references = references; return this; }
}
