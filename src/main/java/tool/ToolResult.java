package tool;

import java.util.Optional;

/**
 * Represents the result of a tool execution.
 * Immutable value object with success/failure semantics.
 */
public final class ToolResult {

    private final boolean success;
    private final String output;
    private final String error;
    private final Object metadata;

    private ToolResult(boolean success, String output, String error, Object metadata) {
        this.success = success;
        this.output = output;
        this.error = error;
        this.metadata = metadata;
    }

    /**
     * Create a successful result.
     */
    public static ToolResult success(String output) {
        return new ToolResult(true, output, null, null);
    }

    /**
     * Create a successful result with metadata.
     */
    public static ToolResult success(String output, Object metadata) {
        return new ToolResult(true, output, null, metadata);
    }

    /**
     * Create a failure result.
     */
    public static ToolResult failure(String error) {
        return new ToolResult(false, null, error, null);
    }

    /**
     * Create a failure result with metadata.
     */
    public static ToolResult failure(String error, Object metadata) {
        return new ToolResult(false, null, error, metadata);
    }

    public boolean isSuccess() {
        return success;
    }

    public Optional<String> getOutput() {
        return Optional.ofNullable(output);
    }

    public Optional<String> getError() {
        return Optional.ofNullable(error);
    }

    public Optional<Object> getMetadata() {
        return Optional.ofNullable(metadata);
    }

    /**
     * Get output or throw if failure.
     */
    public String getOutputOrThrow() {
        if (!success) {
            throw new IllegalStateException("Tool failed: " + error);
        }
        return output;
    }

    @Override
    public String toString() {
        if (success) {
            return "ToolResult{success=true, output='" + output + "'}";
        } else {
            return "ToolResult{success=false, error='" + error + "'}";
        }
    }
}
