package com.github.wordsless.galaxy.core.engine;

import java.util.Map;

public record GenerationParams(
    String model,
    Double temperature,
    Double topP,
    Integer topK,
    Integer maxTokens,
    Double presencePenalty,
    Double frequencyPenalty,
    Integer n,
    Boolean stream,
    Boolean logprobs,
    Integer seed,
    Integer bestOf,
    Map<String, Integer> logitBias
) {
    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private String model;
        private Double temperature;
        private Double topP;
        private Integer topK;
        private Integer maxTokens;
        private Double presencePenalty;
        private Double frequencyPenalty;
        private Integer n;
        private Boolean stream;
        private Boolean logprobs;
        private Integer seed;
        private Integer bestOf;
        private Map<String, Integer> logitBias;
        Builder() {}
        public Builder model(String model) { this.model = model; return this; }
        public Builder temperature(Double temperature) { this.temperature = temperature; return this; }
        public Builder topP(Double topP) { this.topP = topP; return this; }
        public Builder topK(Integer topK) { this.topK = topK; return this; }
        public Builder maxTokens(Integer maxTokens) { this.maxTokens = maxTokens; return this; }
        public Builder presencePenalty(Double presencePenalty) { this.presencePenalty = presencePenalty; return this; }
        public Builder frequencyPenalty(Double frequencyPenalty) { this.frequencyPenalty = frequencyPenalty; return this; }
        public Builder n(Integer n) { this.n = n; return this; }
        public Builder stream(Boolean stream) { this.stream = stream; return this; }
        public Builder logprobs(Boolean logprobs) { this.logprobs = logprobs; return this; }
        public Builder seed(Integer seed) { this.seed = seed; return this; }
        public Builder bestOf(Integer bestOf) { this.bestOf = bestOf; return this; }
        public Builder logitBias(Map<String, Integer> logitBias) { this.logitBias = logitBias; return this; }
        public GenerationParams build() {
            return new GenerationParams(model, temperature, topP, topK, maxTokens, presencePenalty, frequencyPenalty, n, stream, logprobs, seed, bestOf, logitBias);
        }
    }

    public static GenerationParams defaults() {
        return builder()
                .model("deepseek-v4-pro")
                .temperature(0.7)
                .topP(1.0)
                .topK(50)
                .maxTokens(384000)
                .presencePenalty(0.0)
                .frequencyPenalty(0.0)
                .n(1)
                .stream(false)
                .build();
    }
}
