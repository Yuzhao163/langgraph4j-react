package model;

import tool.ToolCall;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Represents the LLM's response after reasoning.
 */
public final class ModelResponse {

    private final String reasoning;
    private final List<ToolCallRequest> toolCalls;
    private final boolean finalAnswer;
    private final String finalAnswerText;

    private ModelResponse(Builder b) {
        this.reasoning = b.reasoning;
        this.toolCalls = b.toolCalls != null ? List.copyOf(b.toolCalls) : Collections.emptyList();
        this.finalAnswer = b.finalAnswer;
        this.finalAnswerText = b.finalAnswerText;
    }

    public static Builder builder() {
        return new Builder();
    }

    public Optional<String> getReasoning() {
        return Optional.ofNullable(reasoning);
    }

    public List<ToolCallRequest> getToolCalls() {
        return toolCalls;
    }

    public boolean isFinalAnswer() {
        return finalAnswer;
    }

    public Optional<String> getFinalAnswerText() {
        return Optional.ofNullable(finalAnswerText);
    }

    public boolean hasToolCalls() {
        return !toolCalls.isEmpty();
    }

    public static final class ToolCallRequest {
        private final String toolName;
        private final java.util.Map<String, Object> parameters;

        public ToolCallRequest(String toolName, java.util.Map<String, Object> parameters) {
            this.toolName = Objects.requireNonNull(toolName);
            this.parameters = parameters != null ? new java.util.HashMap<>(parameters) : new java.util.HashMap<>();
        }

        public String getToolName() {
            return toolName;
        }

        public java.util.Map<String, Object> getParameters() {
            return new java.util.HashMap<>(parameters);
        }

        @Override
        public String toString() {
            return toolName + "(" + parameters + ")";
        }
    }

    public static class Builder {
        private String reasoning;
        private List<ToolCallRequest> toolCalls;
        private boolean finalAnswer;
        private String finalAnswerText;

        public Builder reasoning(String r) { this.reasoning = r; return this; }
        public Builder toolCalls(List<ToolCallRequest> tc) { this.toolCalls = tc; return this; }
        public Builder finalAnswer(boolean f) { this.finalAnswer = f; return this; }
        public Builder finalAnswerText(String t) { this.finalAnswerText = t; return this; }

        public ModelResponse build() {
            return new ModelResponse(this);
        }
    }

    @Override
    public String toString() {
        if (finalAnswer) {
            return "ModelResponse{FINAL: " + finalAnswerText + "}";
        }
        return "ModelResponse{reasoning='" + reasoning + "', toolCalls=" + toolCalls + "}";
    }

    // Suppress warnings for Optional import used in getReasoning/getFinalAnswerText
    @SuppressWarnings("unused")
    private static final class Optional<T> {
        private T value;
        private Optional(T v) { this.value = v; }
    }
}
