package agent;

import model.ModelAdapter;
import model.ModelResponse;
import tool.Tool;
import tool.ToolCall;
import tool.ToolExecutionException;
import tool.ToolResult;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * ReAct (Reasoning + Acting) Agent.
 * 
 * Main loop:
 * 1. Build prompt with user input + conversation history + tool observations
 * 2. Call LLM → get reasoning + tool call(s) or final answer
 * 3. Execute tools SERIALLY (one by one), adding results to state
 * 4. Repeat until LLM produces final answer OR max iterations reached
 * 
 * Key features:
 * - Serial tool execution: tools are executed one at a time, each result fed back to LLM
 * - Iteration detection: prevents infinite loops
 * - Tool validation: checks tool existence before execution
 * - Error handling: tool failures don't crash the loop, they're reported to LLM
 */
public class ReActAgent {

    private final LLMClient llmClient;
    private final Map<String, Tool> tools;
    private final ModelAdapter modelAdapter;
    private final int maxIterations;
    private final String systemPrompt;

    /**
     * Create a ReAct agent.
     *
     * @param llmClient The LLM client for generating responses
     * @param tools List of available tools
     * @param maxIterations Maximum iterations before throwing MaxIterationsException
     */
    public ReActAgent(LLMClient llmClient, List<Tool> tools, int maxIterations) {
        this(llmClient, tools, maxIterations, DEFAULT_SYSTEM_PROMPT);
    }

    /**
     * Create a ReAct agent with custom system prompt.
     */
    public ReActAgent(LLMClient llmClient, List<Tool> tools, int maxIterations, String systemPrompt) {
        this.llmClient = Objects.requireNonNull(llmClient, "llmClient cannot be null");
        this.tools = tools.stream()
            .collect(Collectors.toMap(Tool::getName, Function.identity()));
        this.maxIterations = maxIterations > 0 ? maxIterations : DEFAULT_MAX_ITERATIONS;
        this.systemPrompt = systemPrompt != null ? systemPrompt : DEFAULT_SYSTEM_PROMPT;
        this.modelAdapter = new ModelAdapter();
    }

    /**
     * Execute a user query through the ReAct loop.
     *
     * @param userQuery The user's question or request
     * @return Agent's final response
     * @throws MaxIterationsException if max iterations reached without final answer
     */
    public AgentResult execute(String userQuery) {
        ReActState state = new ReActState();
        
        // Add system prompt
        state.addSystemMessage(buildSystemPrompt());
        
        // Add user query
        state.addUserMessage(userQuery);
        
        return runLoop(state);
    }

    /**
     * Execute with pre-existing state (for multi-turn conversations).
     */
    public AgentResult execute(String userQuery, ReActState existingState) {
        existingState.addUserMessage(userQuery);
        return runLoop(existingState);
    }

    private AgentResult runLoop(ReActState state) {
        int toolSequence = 0;
        
        while (state.getIterationCount() < maxIterations) {
            state.incrementIteration();
            
            // Step 1: Build prompt for LLM
            String prompt = buildPrompt(state);
            
            // Step 2: Call LLM
            String llmResponse = llmClient.generate(prompt);
            state.addAssistantMessage(llmResponse);
            
            // Step 3: Parse LLM response
            Set<String> availableToolNames = tools.keySet();
            ModelResponse modelResponse = modelAdapter.parse(llmResponse, availableToolNames);
            
            // Step 4: Check if final answer
            if (modelResponse.isFinalAnswer()) {
                String finalAnswer = modelResponse.getFinalAnswerText().orElse("");
                state.setFinalAnswer(finalAnswer);
                return AgentResult.success(finalAnswer, state);
            }
            
            // Step 5: Execute tool calls SERIALLY
            // Each tool result is immediately available for the next iteration
            if (modelResponse.hasToolCalls()) {
                for (ModelResponse.ToolCallRequest toolCallReq : modelResponse.getToolCalls()) {
                    toolSequence++;
                    ToolResult result = executeTool(toolCallReq.getToolName(), toolCallReq.getParameters(), toolSequence, state);
                    
                    // If tool failed critically, we still continue but report to LLM
                    if (!result.isSuccess()) {
                        // Log failure but don't abort - let LLM decide next step
                    }
                }
            } else {
                // No tool calls and no final answer - this is unusual
                // Could be LLM asking for clarification, treat as final answer
                state.setFinalAnswer(llmResponse);
                return AgentResult.success(llmResponse, state);
            }
        }
        
        // Max iterations reached
        String partialResult = "Maximum iterations (" + maxIterations + ") reached. " +
            "Tool execution summary:\n" + state.buildToolSummary();
        state.setFinalAnswer(partialResult);
        return AgentResult.maxIterations(
            new MaxIterationsException(maxIterations, state.getIterationCount(), partialResult),
            state
        );
    }

    private ToolResult executeTool(String toolName, Map<String, Object> params, int seq, ReActState state) {
        Tool tool = tools.get(toolName);
        
        ToolCall pendingCall = state.addToolCall(toolName, params, seq);
        
        if (tool == null) {
            // Tool not found - return error
            ToolResult errorResult = ToolResult.failure(
                "Tool '" + toolName + "' not found. Available tools: " + tools.keySet()
            );
            state.completeToolCall(pendingCall, errorResult);
            return errorResult;
        }
        
        try {
            ToolResult result = tool.execute(params);
            state.completeToolCall(pendingCall, result);
            return result;
        } catch (ToolExecutionException e) {
            ToolResult errorResult = ToolResult.failure(
                "Tool execution failed: " + e.getMessage(), e
            );
            state.completeToolCall(pendingCall, errorResult);
            return errorResult;
        } catch (Exception e) {
            ToolResult errorResult = ToolResult.failure(
                "Unexpected error: " + e.getMessage(), e
            );
            state.completeToolCall(pendingCall, errorResult);
            return errorResult;
        }
    }

    private String buildPrompt(ReActState state) {
        StringBuilder sb = new StringBuilder();
        sb.append(systemPrompt).append("\n\n");
        sb.append(state.buildContext());
        sb.append("\nAssistant: ");
        return sb.toString();
    }

    private String buildSystemPrompt() {
        StringBuilder sb = new StringBuilder();
        sb.append("You are a ReAct (Reasoning + Acting) agent.\n\n");
        sb.append("Available tools:\n");
        for (Tool tool : tools.values()) {
            sb.append("- ").append(tool.getName())
              .append(": ").append(tool.getDescription())
              .append("\n");
        }
        sb.append("\n");
        sb.append("Output format:\n");
        sb.append("Reasoning: <your thought process>\n");
        sb.append("ToolCall: tool_name(param1=\"value1\", param2=123)\n");
        sb.append("OR\n");
        sb.append("Final Answer: <your response to the user>\n\n");
        sb.append("IMPORTANT: Execute tools SERIALLY. Call one tool, observe the result, then decide next action.\n");
        sb.append("You can call multiple tools if needed, but they will be executed one by one.\n");
        return sb.toString();
    }

    // ============ Inner Classes ============

    /**
     * LLM client interface - implement to connect to any LLM.
     */
    @FunctionalInterface
    public interface LLMClient {
        /**
         * Generate a response for the given prompt.
         *
         * @param prompt The full prompt including system message and context
         * @return LLM's text response
         */
        String generate(String prompt);
    }

    /**
     * Result of agent execution.
     */
    public static final class AgentResult {
        private final boolean success;
        private final boolean maxIterationsReached;
        private final String response;
        private final ReActState state;
        private final MaxIterationsException maxIterationsException;

        private AgentResult(boolean success, boolean maxIterationsReached, String response,
                           ReActState state, MaxIterationsException maxIterationsException) {
            this.success = success;
            this.maxIterationsReached = maxIterationsReached;
            this.response = response;
            this.state = state;
            this.maxIterationsException = maxIterationsException;
        }

        public static AgentResult success(String response, ReActState state) {
            return new AgentResult(true, false, response, state, null);
        }

        public static AgentResult maxIterations(MaxIterationsException e, ReActState state) {
            return new AgentResult(false, true, e.getPartialResult(), state, e);
        }

        public boolean isSuccess() {
            return success;
        }

        public boolean isMaxIterationsReached() {
            return maxIterationsReached;
        }

        public String getResponse() {
            return response;
        }

        public ReActState getState() {
            return state;
        }

        public Optional<MaxIterationsException> getMaxIterationsException() {
            return Optional.ofNullable(maxIterationsException);
        }

        public List<ToolCall> getToolCalls() {
            return state.getToolCallChain();
        }
    }

    // ============ Constants ============

    private static final int DEFAULT_MAX_ITERATIONS = 10;
    private static final String DEFAULT_SYSTEM_PROMPT = null; // Use the built-in prompt

    // Simple Optional wrapper for internal use
    private static final class Optional<T> {
        private final T value;
        private Optional(T v) { this.value = v; }
        boolean isPresent() { return value != null; }
        T get() { return value; }
        static <T> Optional<T> of(T v) { return new Optional<>(v); }
    }
}
