package model;

import tool.ToolCall;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses LLM text responses into structured ModelResponse objects.
 * 
 * Supports multiple formats:
 * 1. Tool calls: tool_name(param1="value1", param2=123)
 * 2. Final answer: Final Answer: ... or ANSWER: ...
 * 3. Reasoning sections marked by "Reasoning:", "Let me think:", etc.
 */
public class ModelAdapter {

    // Patterns for tool call extraction
    private static final Pattern TOOL_CALL_PATTERN = Pattern.compile(
        "([a-zA-Z_][a-zA-Z0-9_]*)\\s*\\(\\s*([^)]*)\\s*\\)"
    );

    private static final Pattern KV_PARAM_PATTERN = Pattern.compile(
        "([a-zA-Z_][a-zA-Z0-9_]*)\\s*=\\s*(\"[^\"]*\"|'[^']*'|[^,)]+)"
    );

    // Patterns for final answer
    private static final Pattern FINAL_ANSWER_PATTERN = Pattern.compile(
        "(?:Final Answer|ANSWER|最终答案)[:\\s]*(.+?)(?:\\n|$)",
        Pattern.CASE_INSENSITIVE | Pattern.DOTALL
    );

    // Patterns for reasoning extraction
    private static final Pattern REASONING_PATTERN = Pattern.compile(
        "(?:Reasoning|Let me think|思考|推理)[:\\s]*(.+?)(?=(?:Tool call|Final Answer|ANSWER)|$)",
        Pattern.CASE_INSENSITIVE | Pattern.DOTALL
    );

    /**
     * Parse raw LLM text response into structured ModelResponse.
     *
     * @param rawResponse The raw text from LLM
     * @param availableTools List of available tool names (for validation)
     * @return Parsed ModelResponse
     */
    public ModelResponse parse(String rawResponse, Set<String> availableTools) {
        if (rawResponse == null || rawResponse.isBlank()) {
            return ModelResponse.builder()
                .finalAnswer(true)
                .finalAnswerText("")
                .build();
        }

        // Extract reasoning
        String reasoning = extractReasoning(rawResponse);

        // Check for final answer first
        Optional<String> finalAns = extractFinalAnswer(rawResponse);
        if (finalAns.isPresent()) {
            return ModelResponse.builder()
                .reasoning(reasoning)
                .finalAnswer(true)
                .finalAnswerText(finalAns.get().trim())
                .build();
        }

        // Extract tool calls (serial: model can request multiple tools)
        List<ModelResponse.ToolCallRequest> toolCalls = extractToolCalls(rawResponse, availableTools);

        // If no tool calls found and no final answer, treat as final answer
        if (toolCalls.isEmpty()) {
            return ModelResponse.builder()
                .reasoning(reasoning)
                .finalAnswer(true)
                .finalAnswerText(rawResponse.trim())
                .build();
        }

        return ModelResponse.builder()
            .reasoning(reasoning)
            .toolCalls(toolCalls)
            .finalAnswer(false)
            .build();
    }

    /**
     * Parse without tool validation (accepts all tool names).
     */
    public ModelResponse parse(String rawResponse) {
        return parse(rawResponse, Collections.emptySet());
    }

    private String extractReasoning(String response) {
        Matcher m = REASONING_PATTERN.matcher(response);
        if (m.find()) {
            return m.group(1).trim();
        }
        // Return first non-tool-call line as reasoning if no explicit marker
        String[] lines = response.split("\n");
        for (String line : lines) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty() && !TOOL_CALL_PATTERN.matcher(trimmed).matches()) {
                // Don't include final answer lines in reasoning
                if (!FINAL_ANSWER_PATTERN.matcher(trimmed).find()) {
                    return trimmed;
                }
            }
        }
        return null;
    }

    private Optional<String> extractFinalAnswer(String response) {
        Matcher m = FINAL_ANSWER_PATTERN.matcher(response);
        if (m.find()) {
            return Optional.of(m.group(1).trim());
        }
        return Optional.empty();
    }

    private List<ModelResponse.ToolCallRequest> extractToolCalls(String response, Set<String> availableTools) {
        List<ModelResponse.ToolCallRequest> calls = new ArrayList<>();
        
        // Find all tool call patterns in the response
        Matcher matcher = TOOL_CALL_PATTERN.matcher(response);
        
        while (matcher.find()) {
            String toolName = matcher.group(1).trim();
            String paramsStr = matcher.group(2).trim();
            
            // Validate against available tools if list provided
            if (!availableTools.isEmpty() && !availableTools.contains(toolName)) {
                // Tool not in available list - could be hallucinated
                // Still include it but let the caller handle validation
                continue;
            }
            
            Map<String, Object> params = parseParameters(paramsStr);
            calls.add(new ModelResponse.ToolCallRequest(toolName, params));
        }
        
        return calls;
    }

    private Map<String, Object> parseParameters(String paramsStr) {
        Map<String, Object> params = new HashMap<>();
        
        if (paramsStr == null || paramsStr.isBlank()) {
            return params;
        }
        
        Matcher m = KV_PARAM_PATTERN.matcher(paramsStr);
        while (m.find()) {
            String key = m.group(1).trim();
            String value = m.group(2).trim();
            
            // Remove quotes from string values
            if ((value.startsWith("\"") && value.endsWith("\"")) ||
                (value.startsWith("'") && value.endsWith("'"))) {
                value = value.substring(1, value.length() - 1);
            } else {
                // Try to parse as number
                try {
                    if (value.contains(".")) {
                        params.put(key, Double.parseDouble(value));
                    } else {
                        params.put(key, Long.parseLong(value));
                    }
                    continue;
                } catch (NumberFormatException e) {
                    // Keep as string
                }
            }
            
            // Handle boolean
            if (value.equalsIgnoreCase("true")) {
                params.put(key, true);
            } else if (value.equalsIgnoreCase("false")) {
                params.put(key, false);
            } else {
                params.put(key, value);
            }
        }
        
        return params;
    }

    // Simple Optional wrapper
    private static final class Optional<T> {
        private final T value;
        private Optional(T v) { this.value = v; }
        boolean isPresent() { return value != null; }
        T get() { return value; }
        static <T> Optional<T> of(T v) { return new Optional<>(v); }
    }
}
