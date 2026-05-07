package tool;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for Tool-related classes.
 */
class ToolTest {

    private TestTool testTool;

    @BeforeEach
    void setUp() {
        testTool = new TestTool();
    }

    @Test
    @DisplayName("ToolResult.success should create successful result")
    void testSuccessfulResult() {
        ToolResult result = ToolResult.success("output data");

        assertTrue(result.isSuccess());
        assertTrue(result.getOutput().isPresent());
        assertEquals("output data", result.getOutput().get());
        assertTrue(result.getError().isEmpty());
    }

    @Test
    @DisplayName("ToolResult.failure should create failed result")
    void testFailedResult() {
        ToolResult result = ToolResult.failure("error message");

        assertFalse(result.isSuccess());
        assertTrue(result.getOutput().isEmpty());
        assertTrue(result.getError().isPresent());
        assertEquals("error message", result.getError().get());
    }

    @Test
    @DisplayName("ToolResult.getOutputOrThrow should throw on failure")
    void testGetOutputOrThrowOnFailure() {
        ToolResult result = ToolResult.failure("error");

        assertThrows(IllegalStateException.class, result::getOutputOrThrow);
    }

    @Test
    @DisplayName("ToolResult.getOutputOrThrow should return output on success")
    void testGetOutputOrThrowOnSuccess() {
        ToolResult result = ToolResult.success("data");

        assertEquals("data", result.getOutputOrThrow());
    }

    @Test
    @DisplayName("ToolResult should include metadata when provided")
    void testResultMetadata() {
        Map<String, Object> metadata = Map.of("key", "value", "count", 42);
        ToolResult result = ToolResult.success("data", metadata);

        assertTrue(result.getMetadata().isPresent());
        assertEquals(metadata, result.getMetadata().get());
    }

    @Test
    @DisplayName("TestTool should execute with parameters")
    void testToolExecution() throws ToolExecutionException {
        Map<String, Object> params = new HashMap<>();
        params.put("input", "test data");

        ToolResult result = testTool.execute(params);

        assertTrue(result.isSuccess());
        assertEquals("Processed: test data", result.getOutput().get());
    }

    @Test
    @DisplayName("TestTool should throw ToolExecutionException on error")
    void testToolExecutionException() {
        Map<String, Object> params = new HashMap<>();
        params.put("input", "ERROR");

        assertThrows(ToolExecutionException.class, () -> testTool.execute(params));
    }

    @Test
    @DisplayName("ToolCall should track execution state")
    void testToolCallState() {
        // Pending call
        ToolCall pending = ToolCall.pending("test_tool", Map.of("k", "v"), 1);
        assertFalse(pending.isCompleted());
        assertEquals(1, pending.getSequenceNumber());
        assertEquals("test_tool", pending.getToolName());
        assertTrue(pending.getResult().isEmpty());

        // Completed call
        ToolResult result = ToolResult.success("output");
        ToolCall completed = ToolCall.completed("test_tool", Map.of("k", "v"), result, 1);
        
        assertTrue(completed.isCompleted());
        assertTrue(completed.getResult().isPresent());
        assertEquals(result, completed.getResult().get());
    }

    @Test
    @DisplayName("ToolCall parameters should be immutable")
    void testToolCallImmutability() {
        Map<String, Object> params = new HashMap<>();
        params.put("key", "value");
        
        ToolCall call = ToolCall.pending("tool", params, 1);
        
        // Modifying original map should not affect call
        params.put("newKey", "newValue");
        assertEquals(1, call.getParameters().size());
        assertTrue(call.getParameters().containsKey("key"));
        assertFalse(call.getParameters().containsKey("newKey"));
    }

    @Test
    @DisplayName("ToolExecutionException should include tool name and params")
    void testToolExecutionExceptionDetails() {
        Map<String, Object> params = Map.of("key", "value");
        ToolExecutionException ex = new ToolExecutionException(
            "Test error", "test_tool", params
        );

        assertEquals("test_tool", ex.getToolName());
        assertEquals(params, ex.getInputParameters());
        assertTrue(ex.getMessage().contains("Test error"));
    }

    @Test
    @DisplayName("ToolExecutionException should chain causes")
    void testToolExecutionExceptionChaining() {
        RuntimeException cause = new RuntimeException("Inner error");
        ToolExecutionException ex = new ToolExecutionException(
            "Outer error", cause, "tool", null
        );

        assertEquals(cause, ex.getCause());
    }

    @Test
    @DisplayName("Multiple tool calls should maintain sequence order")
    void testToolCallSequence() {
        ToolCall call1 = ToolCall.pending("toolA", Map.of(), 1);
        ToolCall call2 = ToolCall.pending("toolB", Map.of(), 2);
        ToolCall call3 = ToolCall.pending("toolC", Map.of(), 3);

        assertTrue(call1.getSequenceNumber() < call2.getSequenceNumber());
        assertTrue(call2.getSequenceNumber() < call3.getSequenceNumber());
    }

    // Test implementation of Tool interface
    static class TestTool implements Tool {
        @Override
        public String getName() {
            return "test_tool";
        }

        @Override
        public String getDescription() {
            return "A test tool for unit testing";
        }

        @Override
        public ToolResult execute(Map<String, Object> params) throws ToolExecutionException {
            String input = params.getOrDefault("input", "").toString();
            
            if (input.equals("ERROR")) {
                throw new ToolExecutionException("Simulated error", getName(), params);
            }
            
            return ToolResult.success("Processed: " + input);
        }
    }
}
