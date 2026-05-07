# LangGraph4j ReAct Agent Skill

## Overview

This skill provides a complete **ReAct (Reasoning + Acting)** agent implementation in Java using LangGraph4j patterns. The agent can reason about user queries and **serially execute tools** (one after another) until reaching a final answer.

## When to Use

Use this skill when you need to:

- Build an agent that thinks step-by-step before acting
- Implement tool-augmented LLM applications in Java
- Create agents that can call multiple tools in sequence
- Handle complex multi-step workflows (query → action → observation → next action)
- Add error handling and retry logic to tool execution

## Quick Start

### 1. Add Dependency

```xml
<dependency>
    <groupId>dev.langchain4j</groupId>
    <artifactId>langchain4j</artifactId>
    <version>1.0.0</version>
</dependency>
```

### 2. Create Tools

```java
import tool.Tool;
import tool.ToolResult;
import tool.ToolExecutionException;

public class WeatherTool implements Tool {
    @Override
    public String getName() { return "weather"; }
    
    @Override
    public String getDescription() { 
        return "Get weather for a city. Params: city (String)"; 
    }
    
    @Override
    public ToolResult execute(Map<String, Object> params) {
        String city = params.get("city").toString();
        return ToolResult.success("Weather in " + city + ": 22°C");
    }
}
```

### 3. Create LLM Client

```java
ReActAgent.LLMClient llmClient = prompt -> {
    // Call your LLM (OpenAI, Anthropic, local model, etc.)
    return openAiClient.generate(prompt);
};
```

### 4. Create and Run Agent

```java
// Create agent with tools
ReActAgent agent = new ReActAgent(llmClient, List.of(new WeatherTool()), 10);

// Execute
AgentResult result = agent.execute("What's the weather in Tokyo?");

if (result.isSuccess()) {
    System.out.println(result.getResponse());
}
```

## Key Concepts

### ReAct Loop

```
User Query → LLM Thinks → [Tool Call?] 
                    ↓              ↓
               (Final Answer)  Execute Tool 
                                  ↓
                              Observe Result
                                  ↓
                              LLM Thinks Again → [More Tools?]
                                                    ↓
                                               (Final Answer)
```

### Serial Tool Calling

Tools are executed **one at a time**. After each tool:
1. The result is added to the conversation as an "observation"
2. The LLM sees the observation and decides next action
3. Either another tool is called, or a final answer is given

This enables **conditional tool chains** where later tool calls depend on earlier results.

### State Management

`ReActState` tracks:
- Conversation history (messages)
- Tool call chain (all tools called + their results)
- Iteration count
- Final answer

### Error Handling

- **Tool not found**: Reported to LLM, LLM decides how to proceed
- **Tool execution failure**: Error returned as observation, LLM can retry or skip
- **Max iterations**: `MaxIterationsException` thrown, partial result available

## Core Classes

| Class | Role |
|-------|------|
| `ReActAgent` | Main agent with ReAct loop |
| `ReActState` | Conversation and execution state |
| `Tool` | Interface for executable tools |
| `ToolResult` | Success/failure result wrapper |
| `ToolCall` | Immutable tool invocation record |
| `ModelAdapter` | Parses LLM text → structured response |
| `ModelResponse` | Structured LLM response (reasoning + tool calls) |
| `MaxIterationsException` | Thrown when loop exceeds max iterations |

## Configuration

### ReActAgent Constructor

```java
// Basic
new ReActAgent(llmClient, tools, maxIterations)

// With custom system prompt
new ReActAgent(llmClient, tools, maxIterations, customSystemPrompt)
```

### Recommended maxIterations

- Simple queries: 5
- Complex workflows: 10-15
- Deep research: 20+

## Integration with LangGraph4j

This implementation follows LangGraph4j patterns but is standalone. To integrate:

1. Use LangGraph4j's `ChatLanguageModel` as the `LLMClient`
2. Replace the `ModelAdapter` with LangGraph4j's output parsers
3. The `Tool` interface is compatible with LangGraph4j's `@Tool` annotation

Example integration:

```java
ChatLanguageModel model = OpenAiChatModel.builder()
    .apiKey(System.getenv("OPENAI_API_KEY"))
    .build();

ReActAgent.LLMClient client = prompt -> {
    return model.generate(
        SystemMessage.from(prompt),
        AiMessage.from("")
    ).content();
};

ReActAgent agent = new ReActAgent(client, langchain4jTools, 10);
```

## Multi-Turn Conversations

Share state across turns:

```java
ReActState sharedState = new ReActState();

AgentResult r1 = agent.execute("Find user 123", sharedState);
AgentResult r2 = agent.execute("Update their email", sharedState);
AgentResult r3 = agent.execute("Delete the user", sharedState);

// All three turns share history
```

## Output Parsing

The `ModelAdapter` parses LLM responses with these patterns:

```
Reasoning: <thought process>
ToolCall: tool_name(param1="value1")
ToolCall: another_tool(param2=123)
```

Or for final answers:
```
Final Answer: <response to user>
ANSWER: <alternative>
最终答案: <also supported>
```

## Limitations

1. **No parallel tool execution** - tools run serially (by design for ReAct)
2. **LLM prompt engineering critical** - the system prompt and LLM's ability to follow the format affect success
3. **No built-in retries** - implement retry logic in tools or wrap the agent
4. **Single-user state** - ReActState is not thread-safe

## Extension Points

- **Custom LLM Client**: Implement `LLMClient` interface for any LLM
- **Tool Validation**: Override `ReActAgent.executeTool()` for custom validation
- **Output Formatting**: Extend `ModelAdapter` for custom parsing
- **Observability**: Add logging/interceptors in `runLoop()`

## Project Structure

```
src/main/java/
├── agent/
│   ├── ReActAgent.java         # Main agent
│   ├── ReActState.java         # State management
│   └── MaxIterationsException.java
├── tool/
│   ├── Tool.java               # Tool interface
│   ├── ToolResult.java         # Result wrapper
│   ├── ToolCall.java           # Invocation record
│   └── ToolExecutionException.java
├── model/
│   ├── ModelAdapter.java       # LLM response parser
│   └── ModelResponse.java      # Parsed response
└── demo/
    ├── DemoApplication.java    # Basic demo
    └── AdvancedDemo.java       # Advanced demos

src/test/java/
├── agent/ReActAgentTest.java   # Agent tests
└── tool/ToolTest.java          # Tool tests
```

## Testing

```bash
# Run tests
mvn test

# Run demos
mvn compile exec:java -Dexec.mainClass=demo.DemoApplication
mvn compile exec:java -Dexec.mainClass=demo.AdvancedDemo
```
