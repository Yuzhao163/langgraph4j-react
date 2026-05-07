package demo;

import agent.*;
import tool.Tool;
import tool.ToolExecutionException;
import tool.ToolResult;

import java.util.*;

/**
 * Advanced demo showing custom prompts, multi-turn conversations, and error handling.
 */
public class AdvancedDemo {

    public static void main(String[] args) {
        System.out.println("=".repeat(60));
        System.out.println("ReAct Agent - Advanced Demo");
        System.out.println("=".repeat(60));
        System.out.println();

        // Create tools with more complex behavior
        List<Tool> tools = List.of(
            new DatabaseTool(),
            new APITool(),
            new FileTool()
        );

        // Create a more sophisticated mock LLM
        ReActAgent.LLMClient llmClient = new AdvancedMockLLMClient();

        // Example 1: Custom system prompt
        System.out.println("Example 1: Custom system prompt");
        System.out.println("-".repeat(40));
        String customPrompt = """
            You are a helpful data analysis assistant.
            You have access to database, API, and file tools.
            Always provide clear, concise answers.
            If a tool fails, explain what happened and suggest alternatives.
            """;
        
        ReActAgent agent = new ReActAgent(llmClient, tools, 10, customPrompt);
        
        try {
            AgentResult result = agent.execute("Query the users table for all active users");
            System.out.println("Response: " + result.getResponse());
            System.out.println("Success: " + result.isSuccess());
        } catch (Exception e) {
            System.out.println("Error: " + e.getMessage());
        }
        System.out.println();

        // Example 2: Multi-turn conversation
        System.out.println("Example 2: Multi-turn conversation");
        System.out.println("-".repeat(40));
        
        ReActAgent multiTurnAgent = new ReActAgent(llmClient, tools, 10);
        ReActState sharedState = new ReActState();
        
        // Turn 1
        try {
            AgentResult r1 = multiTurnAgent.execute("Find the user with ID 123", sharedState);
            System.out.println("Turn 1 Response: " + r1.getResponse());
            System.out.println("State iterations: " + r1.getState().getIterationCount());
        } catch (Exception e) {
            System.out.println("Error: " + e.getMessage());
        }
        System.out.println();

        // Turn 2 (same state)
        try {
            AgentResult r2 = multiTurnAgent.execute("Now update their email to new@example.com", sharedState);
            System.out.println("Turn 2 Response: " + r2.getResponse());
            System.out.println("State iterations: " + r2.getState().getIterationCount());
            System.out.println("Total tool calls: " + r2.getState().getToolCallChain().size());
        } catch (Exception e) {
            System.out.println("Error: " + e.getMessage());
        }
        System.out.println();

        // Example 3: Error handling - non-existent tool
        System.out.println("Example 3: Error handling (non-existent tool)");
        System.out.println("-".repeat(40));
        
        ReActAgent.LLMClient errorProneClient = prompt -> {
            if (prompt.contains("delete") && prompt.contains("user")) {
                // LLM tries to call a non-existent tool
                return "Reasoning: I need to delete the user, but let me check the available tools.\n" +
                       "ToolCall: delete_user(id=123)";
            }
            return "Final Answer: I can only help with queries, updates, and file operations.";
        };
        
        ReActAgent errorAgent = new ReActAgent(errorProneClient, tools, 5);
        try {
            AgentResult result = errorAgent.execute("Delete user 123");
            System.out.println("Response: " + result.getResponse());
            System.out.println("Tool calls: " + result.getToolCalls());
        } catch (Exception e) {
            System.out.println("Exception: " + e.getMessage());
        }
        System.out.println();

        // Example 4: Max iterations scenario
        System.out.println("Example 4: Max iterations handling");
        System.out.println("-".repeat(40));
        
        ReActAgent.LLMClient loopingClient = prompt -> {
            if (prompt.contains("Observation:")) {
                // Keep calling tools forever (simulating infinite loop)
                return "Reasoning: I need to fetch more data.\n" +
                       "ToolCall: api_call(endpoint=\"data\", page=1)";
            }
            return "Reasoning: I need to gather data from the API.\n" +
                   "ToolCall: api_call(endpoint=\"data\", page=1)";
        };
        
        ReActAgent loopingAgent = new ReActAgent(loopingClient, tools, 3); // Low max iterations
        try {
            AgentResult result = loopingAgent.execute("Fetch all data from the API");
            System.out.println("Response: " + result.getResponse());
            System.out.println("Max iterations reached: " + result.isMaxIterationsReached());
        } catch (MaxIterationsException e) {
            System.out.println("Caught MaxIterationsException!");
            System.out.println("Max allowed: " + e.getMaxIterations());
            System.out.println("Actually reached: " + e.getIterationsReached());
        }
        System.out.println();

        // Example 5: Serial tool calling demonstration
        System.out.println("Example 5: Serial tool calling in action");
        System.out.println("-".repeat(40));
        
        ReActAgent.LLMClient serialClient = prompt -> {
            if (prompt.contains("Observation:") && prompt.contains("first")) {
                // Second tool call after first result
                return "Reasoning: Got the first result, now I need to process it with the second API.\n" +
                       "ToolCall: api_call(endpoint=\"process\", data=\"user_data\")";
            }
            if (prompt.contains("Observation:") && prompt.contains("second")) {
                return "Final Answer: The data has been processed successfully. Results have been saved to the file.";
            }
            // First tool call
            return "Reasoning: User wants a complex workflow. I'll first query the database, then call an API.\n" +
                   "ToolCall: database_query(sql=\"SELECT * FROM users WHERE active=true\")\n" +
                   "ToolCall: api_call(endpoint=\"validate\", data=\"results\")";
        };
        
        ReActAgent serialAgent = new ReActAgent(serialClient, tools, 10);
        try {
            AgentResult result = serialAgent.execute("Get active users, validate them via API, and save results");
            System.out.println("Response: " + result.getResponse());
            System.out.println("Total tool calls: " + result.getToolCalls().size());
            for (var tc : result.getToolCalls()) {
                System.out.println("  " + tc.getSequenceNumber() + ". " + tc.getToolName() + 
                                   " -> " + (tc.getResult().map(r -> r.isSuccess() ? "OK" : "FAIL").orElse("PENDING")));
            }
        } catch (Exception e) {
            System.out.println("Error: " + e.getMessage());
        }

        System.out.println();
        System.out.println("Advanced Demo completed!");
    }

    // ============ Advanced Mock LLM ============

    static class AdvancedMockLLMClient implements ReActAgent.LLMClient {
        private int callCount = 0;

        @Override
        public String generate(String prompt) {
            callCount++;
            System.out.println("[LLM Call #" + callCount + "]");

            if (prompt.contains("Observation:")) {
                return "Final Answer: Query completed successfully. Found 3 active users.";
            }

            if (prompt.contains("SELECT") || prompt.contains("query")) {
                return "Reasoning: I need to execute a database query.\n" +
                       "ToolCall: database_query(sql=\"SELECT * FROM users WHERE active=true\")";
            }

            if (prompt.contains("update") || prompt.contains("email")) {
                return "Reasoning: I need to update the database record.\n" +
                       "ToolCall: database_update(table=\"users\", id=123, email=\"new@example.com\")";
            }

            return "Final Answer: I can help with database queries, API calls, and file operations.";
        }
    }

    // ============ Demo Tools ============

    static class DatabaseTool implements Tool {
        private final Map<String, Object> users = new HashMap<>();

        DatabaseTool() {
            users.put(123, Map.of("id", 123, "name", "Alice", "email", "alice@example.com", "active", true));
            users.put(124, Map.of("id", 124, "name", "Bob", "email", "bob@example.com", "active", true));
            users.put(125, Map.of("id", 125, "name", "Charlie", "email", "charlie@example.com", "active", false));
        }

        @Override
        public String getName() { return "database_query"; }

        @Override
        public String getDescription() {
            return "Query a database table. Parameters: sql (String)";
        }

        @Override
        public ToolResult execute(Map<String, Object> params) {
            String sql = params.get("sql").toString().toLowerCase();
            
            if (sql.contains("select") && sql.contains("active") && sql.contains("true")) {
                List<Map<String, Object>> activeUsers = users.values().stream()
                    .filter(u -> (Boolean) u.get("active"))
                    .toList();
                return ToolResult.success("Found " + activeUsers.size() + " active users: " + activeUsers);
            }
            
            if (sql.contains("select") && sql.contains("where")) {
                return ToolResult.success("Query returned: {id: 123, name: 'Alice', email: 'alice@example.com'}");
            }

            return ToolResult.success("Query executed successfully.");
        }
    }

    static class DatabaseUpdateTool implements Tool {
        @Override
        public String getName() { return "database_update"; }

        @Override
        public String getDescription() {
            return "Update a database record. Parameters: table (String), id (Number), field (String), value";
        }

        @Override
        public ToolResult execute(Map<String, Object> params) {
            String table = params.get("table").toString();
            Object id = params.get("id");
            return ToolResult.success("Updated " + table + " record " + id + " successfully.");
        }
    }

    static class APITool implements Tool {
        private int callCount = 0;

        @Override
        public String getName() { return "api_call"; }

        @Override
        public String getDescription() {
            return "Make an API call. Parameters: endpoint (String), data (optional String)";
        }

        @Override
        public ToolResult execute(Map<String, Object> params) throws ToolExecutionException {
            String endpoint = params.get("endpoint").toString();
            callCount++;
            
            if (endpoint.equals("validate")) {
                return ToolResult.success("API validation successful (call #" + callCount + ")");
            }
            if (endpoint.equals("process")) {
                return ToolResult.success("Data processed successfully (call #" + callCount + ")");
            }
            if (endpoint.equals("data")) {
                Object page = params.get("page");
                if (page != null && page.equals(1)) {
                    return ToolResult.success("first_page: Retrieved page 1 of data with 10 records");
                }
                return ToolResult.success("Retrieved data from endpoint: " + endpoint);
            }

            return ToolResult.success("API call to " + endpoint + " completed.");
        }
    }

    static class FileTool implements Tool {
        @Override
        public String getName() { return "file_save"; }

        @Override
        public String getDescription() {
            return "Save data to a file. Parameters: filename (String), content (String)";
        }

        @Override
        public ToolResult execute(Map<String, Object> params) throws ToolExecutionException {
            String filename = params.get("filename").toString();
            String content = params.getOrDefault("content", "").toString();
            
            // Simulate file save
            return ToolResult.success("Saved " + content.length() + " bytes to " + filename);
        }
    }
}
