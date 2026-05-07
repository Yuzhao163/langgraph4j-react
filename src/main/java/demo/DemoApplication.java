package demo;

import agent.AgentResult;
import agent.ReActAgent;
import tool.Tool;
import tool.ToolExecutionException;
import tool.ToolResult;

import java.util.*;

/**
 * Basic demo showing ReAct agent with serial tool calling.
 */
public class DemoApplication {

    public static void main(String[] args) {
        System.out.println("=".repeat(60));
        System.out.println("ReAct Agent Demo - Basic Usage");
        System.out.println("=".repeat(60));
        System.out.println();

        // Create tools
        List<Tool> tools = List.of(
            new WeatherTool(),
            new CalculatorTool(),
            new SearchTool()
        );

        // Create mock LLM client (simulates LLM responses)
        ReActAgent.LLMClient llmClient = createMockLLMClient();

        // Create agent
        ReActAgent agent = new ReActAgent(llmClient, tools, 10);

        // Example 1: Single tool call
        System.out.println("Example 1: Weather query (single tool call)");
        System.out.println("-".repeat(40));
        try {
            AgentResult result = agent.execute("What's the weather in Tokyo?");
            System.out.println("Response: " + result.getResponse());
            System.out.println("Tool calls made: " + result.getToolCalls().size());
        } catch (Exception e) {
            System.out.println("Error: " + e.getMessage());
        }
        System.out.println();

        // Example 2: Multiple serial tool calls
        System.out.println("Example 2: Multi-step query (serial tool calls)");
        System.out.println("-".repeat(40));
        try {
            AgentResult result = agent.execute(
                "What's the weather in Tokyo AND what's 15 + 27?"
            );
            System.out.println("Response: " + result.getResponse());
            System.out.println("Tool calls made: " + result.getToolCalls().size());
            for (var tc : result.getToolCalls()) {
                System.out.println("  - " + tc);
            }
        } catch (Exception e) {
            System.out.println("Error: " + e.getMessage());
        }
        System.out.println();

        // Example 3: Calculator
        System.out.println("Example 3: Math query");
        System.out.println("-".repeat(40));
        try {
            AgentResult result = agent.execute("Calculate (25 * 4) + 100");
            System.out.println("Response: " + result.getResponse());
        } catch (Exception e) {
            System.out.println("Error: " + e.getMessage());
        }
        System.out.println();

        System.out.println("Demo completed!");
    }

    /**
     * Mock LLM that returns responses based on keywords in the query.
     */
    private static ReActAgent.LLMClient createMockLLMClient() {
        return prompt -> {
            System.out.println("[LLM Received Prompt:\n" + 
                (prompt.length() > 200 ? prompt.substring(0, 200) + "..." : prompt) + 
                "\n]");

            String lower = prompt.toLowerCase();

            // Check if this is after a tool observation
            if (prompt.contains("Observation:")) {
                // Second turn - give final answer based on observations
                if (prompt.contains("weather") && prompt.contains("tokyo")) {
                    return "Final Answer: The weather in Tokyo is 22°C and sunny.";
                }
                if (prompt.contains("calculator") || prompt.contains("+") || prompt.contains("*")) {
                    return "Final Answer: The result of the calculation is 200.";
                }
                if (prompt.contains("search") && prompt.contains("AI")) {
                    return "Final Answer: Based on the search, AI stands for Artificial Intelligence.";
                }
                return "Final Answer: I've gathered the information you requested.";
            }

            // First turn - decide which tool(s) to call
            if (lower.contains("weather") && lower.contains("tokyo")) {
                return "Reasoning: The user wants to know the weather in Tokyo. I'll use the weather tool.\n" +
                       "ToolCall: weather(city=\"Tokyo\")";
            }

            if (lower.contains("15") && lower.contains("27")) {
                return "Reasoning: User wants two things - weather and math. I'll call both tools.\n" +
                       "ToolCall: weather(city=\"Tokyo\")\n" +
                       "ToolCall: calculator(expression=\"15+27\")";
            }

            if (lower.contains("calculator") || lower.contains("calculate") || 
                (lower.contains("25") && lower.contains("4"))) {
                return "Reasoning: The user wants me to calculate a math expression.\n" +
                       "ToolCall: calculator(expression=\"(25 * 4) + 100\")";
            }

            if (lower.contains("search") || lower.contains("AI".toLowerCase())) {
                return "Reasoning: User wants to search for information about AI.\n" +
                       "ToolCall: search(query=\"AI definition\")";
            }

            // No tool needed
            return "Final Answer: I can help with weather, calculations, and searches. What would you like to know?";
        };
    }

    // ============ Demo Tools ============

    static class WeatherTool implements Tool {
        @Override
        public String getName() { return "weather"; }

        @Override
        public String getDescription() {
            return "Get current weather for a city. Parameters: city (String)";
        }

        @Override
        public ToolResult execute(Map<String, Object> params) throws ToolExecutionException {
            String city = params.get("city").toString();
            
            // Simulate weather data
            Map<String, String> weatherData = Map.of(
                "Tokyo", "22°C, sunny",
                "Beijing", "18°C, cloudy",
                "Shanghai", "20°C, partly cloudy",
                "New York", "15°C, rainy"
            );

            String weather = weatherData.getOrDefault(city, "Unknown city");
            return ToolResult.success("Weather in " + city + ": " + weather);
        }
    }

    static class CalculatorTool implements Tool {
        @Override
        public String getName() { return "calculator"; }

        @Override
        public String getDescription() {
            return "Evaluate a math expression. Parameters: expression (String, e.g. \"15+27\" or \"(25*4)+100\")";
        }

        @Override
        public ToolResult execute(Map<String, Object> params) throws ToolExecutionException {
            String expr = params.get("expression").toString();
            
            try {
                // Safe evaluation - only allow numbers and basic operators
                if (!expr.matches("^[0-9+\\-*/().\\s]+$")) {
                    return ToolResult.failure("Invalid expression: only numbers and +-*/ allowed");
                }
                
                // Simple parser for demo (in production use proper expression evaluator)
                double result = evaluateExpression(expr);
                return ToolResult.success(String.valueOf(result));
            } catch (Exception e) {
                return ToolResult.failure("Failed to evaluate: " + e.getMessage());
            }
        }

        private double evaluateExpression(String expr) {
            // Remove spaces
            expr = expr.replace(" ", "");
            
            // Simple recursive descent parser for basic arithmetic
            return parseExpression(expr, new int[]{0});
        }

        private double parseExpression(String expr, int[] pos) {
            double left = parseTerm(expr, pos);
            
            while (pos[0] < expr.length()) {
                char op = expr.charAt(pos[0]);
                if (op != '+' && op != '-') break;
                pos[0]++;
                double right = parseTerm(expr, pos);
                left = (op == '+') ? left + right : left - right;
            }
            
            return left;
        }

        private double parseTerm(String expr, int[] pos) {
            double left = parseFactor(expr, pos);
            
            while (pos[0] < expr.length()) {
                char op = expr.charAt(pos[0]);
                if (op != '*' && op != '/') break;
                pos[0]++;
                double right = parseFactor(expr, pos);
                left = (op == '*') ? left * right : left / right;
            }
            
            return left;
        }

        private double parseFactor(String expr, int[] pos) {
            if (pos[0] >= expr.length()) return 0;
            
            char c = expr.charAt(pos[0]);
            
            if (c == '(') {
                pos[0]++;
                double result = parseExpression(expr, pos);
                if (pos[0] < expr.length() && expr.charAt(pos[0]) == ')') {
                    pos[0]++;
                }
                return result;
            }
            
            // Parse number
            int start = pos[0];
            while (pos[0] < expr.length() && (Character.isDigit(expr.charAt(pos[0])) || expr.charAt(pos[0]) == '.')) {
                pos[0]++;
            }
            
            if (start == pos[0]) return 0;
            return Double.parseDouble(expr.substring(start, pos[0]));
        }
    }

    static class SearchTool implements Tool {
        @Override
        public String getName() { return "search"; }

        @Override
        public String getDescription() {
            return "Search for information. Parameters: query (String)";
        }

        @Override
        public ToolResult execute(Map<String, Object> params) throws ToolExecutionException {
            String query = params.get("query").toString().toLowerCase();
            
            Map<String, String> searchResults = Map.of(
                "ai", "AI stands for Artificial Intelligence - the simulation of human intelligence by machines.",
                "java", "Java is a high-level, class-based, object-oriented programming language.",
                "langgraph", "LangGraph is a library for building stateful multi-actor applications with LLMs."
            );

            // Simple keyword matching
            for (var entry : searchResults.entrySet()) {
                if (query.contains(entry.getKey())) {
                    return ToolResult.success(entry.getValue());
                }
            }

            return ToolResult.success("No specific results found for: " + query);
        }
    }
}
