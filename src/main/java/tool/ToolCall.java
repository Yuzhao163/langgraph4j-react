package tool;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable record of a tool invocation.
 */
public final class ToolCall {

    private final String toolName;
    private final Map<String, Object> parameters;
    private final ToolResult result;
    private final long timestampMs;
    private final int sequenceNumber;

    public ToolCall(String toolName, Map<String, Object> parameters, ToolResult result,
                    long timestampMs, int sequenceNumber) {
        this.toolName = Objects.requireNonNull(toolName, "toolName cannot be null");
        this.parameters = parameters != null ? Collections.unmodifiableMap(new java.util.HashMap<>(parameters)) : Collections.emptyMap();
        this.result = result;
        this.timestampMs = timestampMs;
        this.sequenceNumber = sequenceNumber;
    }

    /**
     * Create a tool call without result (pre-execution).
     */
    public static ToolCall pending(String toolName, Map<String, Object> params, int seq) {
        return new ToolCall(toolName, params, null, System.currentTimeMillis(), seq);
    }

    /**
     * Create a tool call with result (post-execution).
     */
    public static ToolCall completed(String toolName, Map<String, Object> params,
                                     ToolResult result, int seq) {
        return new ToolCall(toolName, params, result, System.currentTimeMillis(), seq);
    }

    public String getToolName() {
        return toolName;
    }

    public Map<String, Object> getParameters() {
        return parameters;
    }

    public Optional<ToolResult> getResult() {
        return Optional.ofNullable(result);
    }

    public long getTimestampMs() {
        return timestampMs;
    }

    public int getSequenceNumber() {
        return sequenceNumber;
    }

    public boolean isCompleted() {
        return result != null;
    }

    @Override
    public String toString() {
        return "ToolCall{#" + sequenceNumber + " " + toolName + "(" + parameters + ") -> " +
               (result != null ? (result.isSuccess() ? "OK" : "FAIL") : "PENDING") + "}";
    }
}
