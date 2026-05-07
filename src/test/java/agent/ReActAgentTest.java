package agent;

import model.ModelResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tool.Tool;
import tool.ToolExecutionException;
import tool.ToolResult;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Unit tests for ReActAgent.
 */
@ExtendWith(MockitoExtension.class)
class ReActAgentTest {

    @Mock
    private Tool mockTool1;

    @Mock
    private Tool mockTool2;

    private ReActAgent.LLMClient mockLlmClient;
    private ReActAgent agent;

    @BeforeEach
    void setUp() {
        when(mockTool1.getName()).thenReturn("tool1");
        when(mockTool1.getDescription()).thenReturn("First test tool");
        
        when(mockTool2.getName()).thenReturn("tool2");
        when(mockTool2.getDescription()).thenReturn("Second test tool");

        mockLlmClient = mock(ReActAgent.LLMClient.class);
        agent = new ReActAgent(mockLlmClient, List.of(mockTool1, mockTool2), 10);
    }

    @Test
    @DisplayName("Should return final answer when LLM produces final answer directly")
    void testFinalAnswerDirect() {
        // Given
        when(mockLlmClient.generate(anyString()))
            .thenReturn("Final Answer: This is the direct answer.");

        // When
        AgentResult result = agent.execute("Simple query");

        // Then
        assertTrue(result.isSuccess());
        assertFalse(result.isMaxIterationsReached());
        assertEquals("This is the direct answer.", result.getResponse());
        assertTrue(result.getToolCalls().isEmpty());
    }

    @Test
    @DisplayName("Should execute tool and return result")
    void testSingleToolExecution() {
        // Given
        when(mockLlmClient.generate(anyString()))
            .thenReturn("Reasoning: I need to call tool1.\nToolCall: tool1(param=\"value\")")
            .thenReturn("Final Answer: Tool executed successfully.");

        when(mockTool1.execute(any()))
            .thenReturn(ToolResult.success("Tool1 output"));

        // When
        AgentResult result = agent.execute("Call tool1 with value");

        // Then
        assertTrue(result.isSuccess());
        assertFalse(result.isMaxIterationsReached());
        assertEquals("Tool executed successfully.", result.getResponse());
        assertEquals(1, result.getToolCalls().size());
        assertEquals("tool1", result.getToolCalls().get(0).getToolName());
    }

    @Test
    @DisplayName("Should execute multiple tools serially")
    void testSerialToolExecution() {
        // Given - LLM requests two tools in sequence
        when(mockLlmClient.generate(anyString()))
            .thenReturn("Reasoning: First call tool1, then tool2.\nToolCall: tool1()\nToolCall: tool2()")
            .thenReturn("Final Answer: Both tools completed.");

        when(mockTool1.execute(any()))
            .thenReturn(ToolResult.success("Tool1 result"));
        when(mockTool2.execute(any()))
            .thenReturn(ToolResult.success("Tool2 result"));

        // When
        AgentResult result = agent.execute("Run tool1 then tool2");

        // Then
        assertTrue(result.isSuccess());
        assertEquals(2, result.getToolCalls().size());
        
        // Verify tools were called in sequence
        verify(mockTool1).execute(any());
        verify(mockTool2).execute(any());
    }

    @Test
    @DisplayName("Should handle tool execution failure gracefully")
    void testToolFailureHandling() {
        // Given
        when(mockLlmClient.generate(anyString()))
            .thenReturn("Reasoning: I'll try tool1.\nToolCall: tool1()")
            .thenReturn("Final Answer: Tool failed but continuing.");

        when(mockTool1.execute(any()))
            .thenReturn(ToolResult.failure("Tool1 error: connection timeout"));

        // When
        AgentResult result = agent.execute("Execute tool1");

        // Then
        assertTrue(result.isSuccess()); // Agent still succeeds
        assertEquals(1, result.getToolCalls().size());
        assertFalse(result.getToolCalls().get(0).getResult().get().isSuccess());
        assertTrue(result.getToolCalls().get(0).getResult().get().getError().get()
            .contains("connection timeout"));
    }

    @Test
    @DisplayName("Should throw MaxIterationsException when max iterations reached")
    void testMaxIterations() {
        // Given - LLM keeps requesting the same tool
        when(mockLlmClient.generate(anyString()))
            .thenReturn("Reasoning: Need more data.\nToolCall: tool1()");

        when(mockTool1.execute(any()))
            .thenReturn(ToolResult.success("Data chunk 1"));

        // Use very low max iterations
        ReActAgent smallAgent = new ReActAgent(mockLlmClient, List.of(mockTool1), 2);

        // When
        AgentResult result = smallAgent.execute("Get all data");

        // Then
        assertFalse(result.isSuccess());
        assertTrue(result.isMaxIterationsReached());
        assertNotNull(result.getMaxIterationsException().get());
        assertEquals(2, result.getMaxIterationsException().get().getMaxIterations());
    }

    @Test
    @DisplayName("Should handle non-existent tool gracefully")
    void testNonExistentTool() {
        // Given - LLM requests a tool that doesn't exist
        when(mockLlmClient.generate(anyString()))
            .thenReturn("Reasoning: I need nonexistent_tool.\nToolCall: nonexistent_tool()")
            .thenReturn("Final Answer: Tool not found error handled.");

        // When
        AgentResult result = agent.execute("Call a fake tool");

        // Then
        assertTrue(result.isSuccess());
        assertEquals(1, result.getToolCalls().size());
        // Tool call exists but failed because tool wasn't found
        assertFalse(result.getToolCalls().get(0).getResult().get().isSuccess());
    }

    @Test
    @DisplayName("Should track conversation history in state")
    void testConversationHistory() {
        // Given
        when(mockLlmClient.generate(anyString()))
            .thenReturn("Reasoning: Using tool1.\nToolCall: tool1()")
            .thenReturn("Final Answer: Done.");

        when(mockTool1.execute(any()))
            .thenReturn(ToolResult.success("output"));

        // When
        AgentResult result = agent.execute("First message");

        // Then
        ReActState state = result.getState();
        assertTrue(state.getIterationCount() > 0);
        assertFalse(state.getObservationLog().isEmpty());
    }

    @Test
    @DisplayName("Should support multi-turn conversation with shared state")
    void testMultiTurnConversation() {
        // Given
        when(mockLlmClient.generate(anyString()))
            .thenReturn("Reasoning: Querying database.\nToolCall: tool1(id=123)")
            .thenReturn("Final Answer: Found user 123.")
            .thenReturn("Reasoning: Updating user.\nToolCall: tool2(id=123, email=new@example.com)")
            .thenReturn("Final Answer: Updated successfully.");

        when(mockTool1.execute(any()))
            .thenReturn(ToolResult.success("{id: 123, name: 'Alice'}"));
        when(mockTool2.execute(any()))
            .thenReturn(ToolResult.success("Update successful"));

        ReActState sharedState = new ReActState();

        // When - Turn 1
        AgentResult result1 = agent.execute("Find user 123", sharedState);

        // When - Turn 2 (same state)
        AgentResult result2 = agent.execute("Update their email", sharedState);

        // Then
        assertEquals(2, result1.getToolCalls().size() + result2.getToolCalls().size());
        assertEquals(2, sharedState.getIterationCount());
    }

    @Test
    @DisplayName("Should parse LLM response with reasoning and tool call")
    void testModelResponseParsing() {
        // Given
        String llmResponse = """
            Reasoning: The user wants to know the weather. Let me check.
            ToolCall: weather(city="Tokyo")
            """;

        when(mockLlmClient.generate(anyString()))
            .thenReturn(llmResponse)
            .thenReturn("Final Answer: Tokyo is sunny.");

        when(mockTool1.getName()).thenReturn("weather");
        when(mockTool1.getDescription()).thenReturn("Get weather");
        when(mockTool1.execute(any())).thenReturn(ToolResult.success("Sunny, 22C"));

        ReActAgent weatherAgent = new ReActAgent(
            mockLlmClient, 
            List.of(mockTool1), 
            10
        );

        // When
        AgentResult result = weatherAgent.execute("Weather in Tokyo?");

        // Then
        assertTrue(result.isSuccess());
        assertEquals(1, result.getToolCalls().size());
        assertEquals("weather", result.getToolCalls().get(0).getToolName());
    }

    @Test
    @DisplayName("Should handle empty LLM response")
    void testEmptyLlmResponse() {
        // Given
        when(mockLlmClient.generate(anyString()))
            .thenReturn("")
            .thenReturn("Final Answer: Got empty response.");

        // When
        AgentResult result = agent.execute("Test query");

        // Then
        // Should treat empty response as requiring final answer
        assertTrue(result.isSuccess() || result.isMaxIterationsReached());
    }

    @Test
    @DisplayName("Should use custom system prompt")
    void testCustomSystemPrompt() {
        // Given
        String customPrompt = "You are a数学助手. Use calculator tool for all math.";
        
        when(mockLlmClient.generate(argThat(prompt -> prompt.contains("数学助手"))))
            .thenReturn("Final Answer: Custom prompt detected.");

        // When
        ReActAgent customAgent = new ReActAgent(
            mockLlmClient, 
            List.of(mockTool1), 
            10, 
            customPrompt
        );
        AgentResult result = customAgent.execute("1+1=?");

        // Then
        assertTrue(result.isSuccess());
        verify(mockLlmClient).generate(argThat(prompt -> prompt.contains("数学助手")));
    }
}
