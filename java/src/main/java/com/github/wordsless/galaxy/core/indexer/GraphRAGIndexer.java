package com.github.wordsless.galaxy.core.indexer;

import com.github.wordsless.galaxy.core.entity.Document;
import com.github.wordsless.galaxy.core.entity.NER;
import com.github.wordsless.galaxy.core.preprocessor.NERService;

import java.util.*;
import java.util.logging.Logger;

/**
 * GraphRAGIndexer — Graph RAG indexer.
 *
 * <p>Builds a full entity-relation graph from documents using NER +
 * relation extraction. Stores the graph as an adjacency list and
 * enriches documents with graph context.
 */
public class GraphRAGIndexer implements DocumentIndexer {

    private static final Logger log = Logger.getLogger(GraphRAGIndexer.class.getName());

    private final NERService nerService;

    /** Adjacency list: entity -> (relation -> [target entities]) */
    private final Map<String, Map<String, Set<String>>> adjacencyList = new HashMap<>();

    /** Entity co-occurrence count */
    private final Map<String, Integer> entityFrequency = new HashMap<>();

    /** Document -> entities mapping */
    private final Map<Long, Set<String>> docEntities = new HashMap<>();

    /** Entity -> documents mapping */
    private final Map<String, Set<Long>> entityDocs = new HashMap<>();

    /** Relationship storage: list of (subject, relation, object) triples */
    private final List<RelationTriple> relations = new ArrayList<>();

    private boolean indexed = false;

    public GraphRAGIndexer(NERService nerService) {
        this.nerService = nerService;
    }

    @Override
    public List<Document> index(List<Document> documents) {
        if (documents == null || documents.isEmpty()) return List.of();

        // Clear previous index
        adjacencyList.clear();
        entityFrequency.clear();
        docEntities.clear();
        entityDocs.clear();
        relations.clear();
        indexed = false;

        // Step 1: Extract entities from each document
        for (Document doc : documents) {
            List<NER> entities = extractEntities(doc);
            Set<String> entityNames = new HashSet<>();
            for (NER ner : entities) {
                String name = ner.getText().toLowerCase().trim();
                entityNames.add(name);
                entityFrequency.merge(name, 1, Integer::sum);
                entityDocs.computeIfAbsent(name, k -> new HashSet<>()).add(doc.getId());
            }
            docEntities.put(doc.getId(), entityNames);
        }

        // Step 2: Build co-occurrence graph
        buildCooccurrenceGraph(documents);

        // Step 3: Extract explicit relations (subject-relation-object triples)
        extractRelations(documents);

        indexed = true;

        log.fine("GraphRAGIndexer: indexed " + documents.size() + " docs, "
                + adjacencyList.size() + " entities, " + relations.size() + " relations");

        // Step 4: Enrich documents with graph context
        List<Document> enhanced = new ArrayList<>();
        for (Document doc : documents) {
            String graphContext = buildGraphContext(doc);
            String enhancedContent = doc.getContent();
            if (!graphContext.isBlank()) {
                enhancedContent = "[Graph Context]\n" + graphContext + "\n\n" + enhancedContent;
            }
            enhanced.add(new Document(doc.getId(), doc.getTitle(), enhancedContent));
        }

        return enhanced;
    }

    /**
     * Extracts named entities from a document using the NER service.
     */
    private List<NER> extractEntities(Document doc) {
        if (nerService == null) return List.of();
        String text = (doc.getTitle() != null ? doc.getTitle() + ". " : "") + doc.getContent();
        try {
            return nerService.extract(text);
        } catch (Exception e) {
            log.warning("NER extraction failed for doc " + doc.getId() + ": " + e.getMessage());
            return List.of();
        }
    }

    /**
     * Builds co-occurrence graph: entities that appear in the same document
     * are linked with a "co_occurs_with" relation.
     */
    private void buildCooccurrenceGraph(List<Document> documents) {
        for (var entry : docEntities.entrySet()) {
            List<String> entities = new ArrayList<>(entry.getValue());
            for (int i = 0; i < entities.size(); i++) {
                for (int j = i + 1; j < entities.size(); j++) {
                    String a = entities.get(i);
                    String b = entities.get(j);
                    addRelation(a, "co_occurs_with", b);
                    addRelation(b, "co_occurs_with", a);
                }
            }
        }
    }

    /**
     * Extracts explicit relations from document content using pattern matching.
     */
    private void extractRelations(List<Document> documents) {
        for (Document doc : documents) {
            String content = (doc.getTitle() != null ? doc.getTitle() + ". " : "") + doc.getContent();
            String lower = content.toLowerCase();
            Set<String> docEntitySet = docEntities.getOrDefault(doc.getId(), Set.of());

            List<String> entityList = new ArrayList<>(docEntitySet);
            for (int i = 0; i < entityList.size(); i++) {
                for (int j = i + 1; j < entityList.size(); j++) {
                    String a = entityList.get(i);
                    String b = entityList.get(j);

                    // Check for proximity-based relations
                    int posA = lower.indexOf(a);
                    int posB = lower.indexOf(b);
                    if (posA >= 0 && posB >= 0 && Math.abs(posA - posB) < 200) {
                        // Extract relation word between entities
                        String between = extractRelationWord(lower, posA, posB);
                        if (between != null && !between.isBlank()) {
                            addRelation(a, between, b);
                        }
                    }
                }
            }
        }
    }

    private String extractRelationWord(String text, int posA, int posB) {
        int start = Math.min(posA, posB);
        int end = Math.max(posA, posB);
        String segment = text.substring(start, end);

        // Common relation words
        String[] relationWords = {"is_a", "part_of", "located_in", "contains", "related_to",
                "works_at", "studies", "develops", "creates", "manages", "uses"};
        for (String rel : relationWords) {
            if (segment.contains(rel)) return rel;
        }
        return "related_to";
    }

    private void addRelation(String subject, String relation, String object) {
        adjacencyList.computeIfAbsent(subject, k -> new HashMap<>())
                .computeIfAbsent(relation, k -> new HashSet<>())
                .add(object);
        relations.add(new RelationTriple(subject, relation, object));
    }

    /**
     * Builds graph context for a document (neighbors and paths).
     */
    private String buildGraphContext(Document doc) {
        Set<String> entities = docEntities.getOrDefault(doc.getId(), Set.of());
        if (entities.isEmpty()) return "";

        StringBuilder sb = new StringBuilder();

        // Direct relations
        for (String entity : entities) {
            Map<String, Set<String>> rels = adjacencyList.get(entity);
            if (rels == null) continue;

            for (var entry : rels.entrySet()) {
                String relation = entry.getKey();
                for (String target : entry.getValue()) {
                    sb.append(entity).append(" —[").append(relation).append("]→ ").append(target).append("\n");
                }
            }
        }

        // Entity frequency context
        sb.append("\nEntity frequencies:\n");
        for (String entity : entities) {
            int freq = entityFrequency.getOrDefault(entity, 0);
            sb.append("- ").append(entity).append(": ").append(freq).append(" docs\n");
        }

        return sb.toString().trim();
    }

    /**
     * Queries the graph for entities related to a set of seed terms.
     */
    public Set<String> queryGraph(Set<String> seedEntities, int maxHops) {
        Set<String> results = new HashSet<>();
        Set<String> visited = new HashSet<>(seedEntities);
        Set<String> frontier = new HashSet<>(seedEntities);

        for (int hop = 0; hop < maxHops && !frontier.isEmpty(); hop++) {
            Set<String> nextFrontier = new HashSet<>();
            for (String entity : frontier) {
                Map<String, Set<String>> rels = adjacencyList.get(entity);
                if (rels == null) continue;
                for (Set<String> targets : rels.values()) {
                    for (String target : targets) {
                        results.add(target);
                        if (visited.add(target)) {
                            nextFrontier.add(target);
                        }
                    }
                }
            }
            frontier = nextFrontier;
        }

        return results;
    }

    /** Returns a copy of the adjacency list for inspection */
    public Map<String, Map<String, Set<String>>> getAdjacencyList() {
        return Collections.unmodifiableMap(adjacencyList);
    }

    /** Returns all relation triples */
    public List<RelationTriple> getRelations() {
        return Collections.unmodifiableList(relations);
    }

    /** Returns index statistics */
    public Map<String, Object> getStats() {
        int totalRels = relations.size();
        return Map.of(
                "entities", adjacencyList.size(),
                "relations", totalRels,
                "documents", docEntities.size(),
                "indexed", indexed
        );
    }

    /** Represents a subject-relation-object triple. */
    public record RelationTriple(String subject, String relation, String object) {}
}
