# LangGraph4j ReAct Agent Architecture

## Overview

This document provides an in-depth look at the ReAct agent architecture, the reasoning-action loop, serial tool calling mechanics, state management, and edge case handling.

## The ReAct Pattern

**ReAct = Reasoning + Acting**

The core idea: instead of just calling tools, the agent first **reasons** about what to do, then acts, then observes the result, then reasons again.

```
┌─────────────────────────────────────────────────────────────────┐
│                         REACT LOOP                               │
│                                                                  │
│  ┌──────────┐     ┌─────────┐     ┌───────────┐     ┌────────┐ │
│  │   USER   │────▶│   LLM   │────▶│  DECISION │────▶│ ACTION │ │
│  │  QUERY   │     │ THINKS  │     │           │     │        │ │
│  └──────────┘     └─────────┘     └───────────┘     └────────┘ │
│                                         │              │        │
│                                  ┌──────▼──────┐       │        │
│                                  │   No Tool  │       │        │
│                                  │   Needed?   │       │        │
│                                  └─────────────┘       │        │
│                                         │              ▼        │
│                                  ┌─────────────┐  ┌─────────┐  │
│                                  │ Final Answer│◀─│ EXECUTE │  │
│                                  │   Return    │  │  TOOL   │  │
│                                  └─────────────┘  └─────────┘  │
│                                                             │    │
│                                         ┌────────────────────┘    │
│                                         ▼                         │
│                                  ┌─────────────┐                  │
│                                  │  OBSERVATION│                  │
│                                  │  (Add to    │                  │
│                                  │   Context)  │                  │
│                                  └─────────────┘                  │
│                                         │                          │
│                                         └──────────────────────────┘
└─────────────────────────────────────────────────────────────────┘
```

## Serial Tool Calling Deep Dive

### Why Serial?

Many agent frameworks execute tools in parallel (e.g., "call all tools at once"). Serial execution is **intentional** in ReAct because:

1. **Conditional Execution**: A later tool may depend on an earlier tool's result
2. **Token Efficiency**: Each tool result is added to context, influencing next decision
3. **Debuggability**: Easy to trace exactly what happened and in what order
4. **Alignment**: Matches how humans actually solve complex problems

### Serial Execution Flow

```
User: "What's the weather in Tokyo and is it warm enough to swim?"

Turn 1:
├── LLM thinks: "User wants weather AND a判断 about swimming"
├── LLM decides: "I need to check weather first, then decide about swimming"
└── LLM outputs: ToolCall(weather, city="Tokyo")

        ↓ Tool executes

Turn 2:
├── Agent adds to context: "Observation: Weather in Tokyo is 28°C"
├── LLM thinks: "28°C is warm, let me check if it's beach weather"
├── LLM decides: "I have enough info for swimming判断"
└── LLM outputs: Final Answer: "Yes, it's 28°C in Tokyo - great for swimming!"

(Loop ends - 1 tool call, 1 iteration)
```

### Multi-Tool Serial Example

```
User: "Transfer $100 from account A to B, then notify both users"

Turn 1:
├── LLM: "This requires two steps"
└── ToolCall(transfer, from="A", to="B", amount=100)

Turn 2:
├── Observation: "Transfer successful, new balances: A=$400, B=$600"
├── LLM: "Good, now I need to notify users A and B"
└── ToolCall(notify, user="A", message="You sent $100 to B")

Turn 3:
├── Observation: "User A notified"
├── LLM: "Now notify user B"
└── ToolCall(notify, user="B", message="You received $100 from A")

Turn 4:
├── Observation: "User B notified"
├── LLM: "All done"
└── Final Answer: "Transfer complete. Both users have been notified."
```

## State Machine

```
                    ┌─────────────┐
                    │   START    │
                    │  (User     │
                    │   Query)   │
                    └─────┬──────┘
                          │
                          ▼
                    ┌─────────────┐
         ┌─────────│   LLM       │
         │          │   THINK     │
         │          └──────┬──────┘
         │                 │
         │     ┌───────────┼───────────┐
         │     │           │           │
         │     ▼           ▼           ▼
         │  [ToolCall] [FinalAns] [MaxIter?]
         │     │           │           │
         │     │           │           │
         │     ▼           │           ▼
         │  ┌──────────┐    │    ┌────────────┐
         │  │ Execute  │    │    │ MAX ITER   │
         │  │  Tool    │    │    │ EXCEEDED   │
         │  └────┬─────┘    │    │ (Exception)│
         │       │          │    └────────────┘
         │       ▼          │
         │  ┌──────────┐   │
         │  │ Observe  │───┘
         │  │ Result   │
         │  └────┬─────┘
         │       │
         │       ▼
         └───────┘
```

## Class Design

### ReActAgent

The main orchestrator. Key responsibilities:

1. **Loop Control**: Manages iteration count, prevents infinite loops
2. **Prompt Building**: Constructs the full prompt with history + observations
3. **Tool Routing**: Maps tool names to Tool implementations
4. **Result Aggregation**: Collects tool results into state

```java
public AgentResult runLoop(ReActState state) {
    while (state.getIterationCount() < maxIterations) {
        state.incrementIteration();
        
        // 1. Build prompt
        String prompt = buildPrompt(state);
        
        // 2. Get LLM response
        String llmResponse = llmClient.generate(prompt);
        
        // 3. Parse response
        ModelResponse mr = modelAdapter.parse(llmResponse);
        
        // 4. Check for final answer
        if (mr.isFinalAnswer()) {
            return AgentResult.success(mr.getFinalAnswerText(), state);
        }
        
        // 5. Execute tools SERIALLY
        for (ToolCallRequest tcr : mr.getToolCalls()) {
            ToolResult tr = executeTool(tcr);
            state.completeToolCall(call, tr);
        }
    }
    
    throw new MaxIterationsException(...);
}
```

### ReActState

Maintains all state across the loop. Key invariants:

- `messages` - always in chronological order
- `toolCallChain` - tools called in order
- `observationLog` - grows after each tool execution
- `iterationCount` - monotonically increasing

### ModelAdapter

Critical component that parses unstructured LLM text into structured data.

**Challenge**: LLMs output free-form text. We need to extract:
- Reasoning/thinking (for transparency)
- Tool calls (structured requests)
- Final answers

**Approach**: Regex-based extraction with fallbacks.

### Tool Interface

Simple but opinionated design:

```java
public interface Tool {
    String getName();           // Unique identifier
    String getDescription();   // For LLM to know when to use
    ToolResult execute(Map<String, Object> params) 
        throws ToolExecutionException;
}
```

**Design Decisions**:

1. **Map<String, Object> params** - flexible, LLM-friendly
2. **ToolResult not raw value** - always has success/failure semantics
3. **Checked exception available** - ToolExecutionException for failures

## Edge Cases & Handling

### 1. Tool Not Found

```java
// LLM requests "nonexistent_tool"
// Agent handles gracefully:

Tool tool = tools.get(toolName);
if (tool == null) {
    ToolResult error = ToolResult.failure(
        "Tool '" + toolName + "' not found. " +
        "Available: " + tools.keySet()
    );
    state.completeToolCall(pending, error);
    // Loop continues - LLM sees error and can retry or give up
}
```

### 2. Tool Execution Error

```java
try {
    result = tool.execute(params);
} catch (ToolExecutionException e) {
    result = ToolResult.failure(e.getMessage(), e);
} catch (Exception e) {
    // Catch-all for unexpected errors
    result = ToolResult.failure("Unexpected: " + e.getMessage(), e);
}
// LLM sees failure, decides how to proceed
```

### 3. LLM Returns No Tool Call and No Final Answer

```java
if (!modelResponse.hasToolCalls() && !modelResponse.isFinalAnswer()) {
    // Unusual case - LLM might be asking for clarification
    // Treat as final answer
    state.setFinalAnswer(llmResponse);
    return AgentResult.success(llmResponse, state);
}
```

### 4. Max Iterations Reached

```java
if (state.getIterationCount() >= maxIterations) {
    String summary = state.buildToolSummary();
    state.setFinalAnswer(summary);
    return AgentResult.maxIterations(
        new MaxIterationsException(maxIterations, count, summary),
        state
    );
}
```

### 5. Empty LLM Response

```java
if (rawResponse == null || rawResponse.isBlank()) {
    return ModelResponse.builder()
        .finalAnswer(true)
        .finalAnswerText("I couldn't generate a response.")
        .build();
}
```

### 6. Invalid Parameters

```java
// Tool receives unexpected parameters
public ToolResult execute(Map<String, Object> params) {
    String required = params.getOrDefault("required_param", null);
    if (required == null) {
        return ToolResult.failure(
            "Missing required parameter: required_param"
        );
    }
    // ... continue
}
```

## Extension Points

### Custom Tool Validation

Override tool call validation:

```java
// In ReActAgent, override executeTool:
protected ToolResult executeTool(String toolName, Map<String, Object> params, ...) {
    // Add custom validation
    if (toolName.equals("delete") && !hasPermission()) {
        return ToolResult.failure("Permission denied");
    }
    // ... standard execution
}
```

### Custom Output Parsing

Extend ModelAdapter for custom LLM output formats:

```java
public class CustomModelAdapter extends ModelAdapter {
    @Override
    public ModelResponse parse(String raw, Set<String> availableTools) {
        // Try custom format first
        CustomResponse custom = tryParseCustom(raw);
        if (custom != null) {
            return custom.toModelResponse();
        }
        // Fall back to default parsing
        return super.parse(raw, availableTools);
    }
}
```

### Logging/Tracing Interceptor

Add observability:

```java
// Wrap the runLoop with logging
private AgentResult runLoopWithLogging(ReActState state) {
    long start = System.currentTimeMillis();
    
    try {
        return runLoop(state);
    } finally {
        long duration = System.currentTimeMillis() - start;
        logger.info("ReAct completed: {} iterations, {} tools, {}ms",
            state.getIterationCount(),
            state.getToolCallChain().size(),
            duration
        );
    }
}
```

### Retry Logic

Implement per-tool retry:

```java
protected ToolResult executeToolWithRetry(Tool tool, Map<String, Object> params, int maxRetries) {
    for (int i = 0; i < maxRetries; i++) {
        try {
            return tool.execute(params);
        } catch (ToolExecutionException e) {
            if (i == maxRetries - 1) throw e;
            // Exponential backoff
            Thread.sleep((long) Math.pow(2, i) * 100);
        }
    }
    throw new AssertionError("Unreachable");
}
```

## Comparison with LangGraph4j

| Aspect | This Implementation | LangGraph4j |
|--------|---------------------|-------------|
| Tool calling | Serial (ReAct) | Can be parallel |
| State | Custom ReActState | Graph state |
| Loop control | Manual | Framework-managed |
| Flexibility | High (all code) | Medium (follows patterns) |
| Dependencies | Minimal | Full LangGraph4j |
| Learning curve | Understand ReAct | Learn LangGraph4j |

This implementation is **standalone** and can be used without LangGraph4j. For production systems needing complex graph workflows, parallel execution, or persistence, consider LangGraph4j directly.

## Performance Considerations

1. **Context length**: Each tool result adds to LLM context. For many tools, consider summarization.
2. **Iteration count**: Higher counts = more LLM calls = more cost and latency.
3. **Tool result size**: Return concise results when possible.
4. **State serialization**: ReActState is not serialized; implement if needed.

## Security Considerations

1. **Tool injection**:LLM can only call registered tools. Validate tool names.
2. **Parameter injection**: Tools should validate/sanitize inputs.
3. **Rate limiting**: Implement at LLM client or agent level.
4. **Audit trail**: ToolCall chain provides full execution history.

## Future Extensions

- **Parallel tool execution** mode (optional, non-ReAct)
- **Tool result caching** to avoid re-execution
- **Sub-agents** for parallel sub-problems
- **State persistence** (serialize ReActState)
- **Streaming** responses (partial reasoning visible)
