package com.react.demo;

import com.react.agent.ReActAgent;
import com.react.model.ModelAdapter;
import com.react.model.ModelResponse;
import com.react.state.ReActState;
import com.react.tool.Tool;
import com.react.tool.ToolResult;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.openai.OpenAiChatModel;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * 高级 Demo：展示 ReAct Agent 的高级特性
 * 
 * 特性：
 * 1. 自定义 prompt builder
 * 2. 多轮对话支持
 * 3. 中间结果处理
 * 4. 错误恢复机制
 */
public class AdvancedDemo {

    public static void main(String[] args) {
        // 创建 LLM 模型
        ChatLanguageModel model = OpenAiChatModel.builder()
                .apiKey(System.getenv("OPENAI_API_KEY"))
                .modelName("gpt-4")
                .temperature(0.7)
                .build();

        // 创建工具注册表
        Map<String, Tool> tools = createToolRegistry();

        // 自定义 prompt builder
        Function<ReActState, String> customPromptBuilder = state -> {
            StringBuilder prompt = new StringBuilder();
            prompt.append("You are an expert data analyst AI.\n\n");
            prompt.append("Available tools:\n");
            for (Map.Entry<String, Tool> entry : tools.entrySet()) {
                prompt.append("- ").append(entry.getKey())
                        .append(": ").append(entry.getValue().getDescription())
                        .append("\n");
            }
            prompt.append("\nConversation:\n");
            for (String msg : state.getMessages()) {
                prompt.append(msg).append("\n");
            }
            prompt.append("\nAnalyze the data and provide insights.\n");
            return prompt.toString();
        };

        // 创建 Agent
        ReActAgent agent = ReActAgent.builder()
                .model(model)
                .tools(tools.values().toArray(new Tool[0]))
                .maxIterations(10)
                .systemPrompt("You are an expert data analyst.")
                .promptBuilder(customPromptBuilder)
                .build();

        // ===== 场景 1: 数据分析任务 =====
        System.out.println("=== Scenario 1: Data Analysis ===\n");
        ReActState result1 = agent.run(
                "Analyze this dataset: sales = [100, 200, 150, 300, 250]. Calculate total, average, and max."
        );

        System.out.println("\n--- Analysis Result ---");
        System.out.println("Iterations: " + result1.getIterationCount());
        System.out.println("Final Answer:\n" + result1.getFinalResponse());
        printIntermediateResults(result1);

        // ===== 场景 2: 多轮对话 =====
        System.out.println("\n\n=== Scenario 2: Multi-turn Conversation ===\n");
        ReActState context = result1; // 使用上一轮的结果作为上下文

        ReActState result2 = agent.run(
                "Now show me the growth rate compared to previous data.",
                context
        );

        System.out.println("\n--- Follow-up Result ---");
        System.out.println("Iterations: " + result2.getIterationCount());
        System.out.println("Tool Calls: " + result2.getToolCalls().size());
        System.out.println("Final Answer:\n" + result2.getFinalResponse());

        // ===== 场景 3: 复杂任务链 =====
        System.out.println("\n\n=== Scenario 3: Complex Task Chain ===\n");
        ReActState result3 = agent.run(
                "Find the current population of Tokyo, then calculate how many hospitals would be needed " +
                "if each hospital serves 10,000 people."
        );

        System.out.println("\n--- Complex Task Result ---");
        System.out.println("Iterations: " + result3.getIterationCount());
        System.out.println("Tool Calls:");
        result3.getToolCalls().forEach(call ->
                System.out.println("  - " + call.getToolName() + "(" + call.getInput() + ")")
        );
        System.out.println("Final Answer:\n" + result3.getFinalResponse());

        // ===== 场景 4: 错误处理演示 =====
        System.out.println("\n\n=== Scenario 4: Error Handling ===\n");
        ReActState result4 = agent.run(
                "Try to divide 100 by 0 and tell me what happens."
        );

        System.out.println("\n--- Error Handling Result ---");
        System.out.println("Iterations: " + result4.getIterationCount());
        System.out.println("Has error in intermediate results: " +
                result4.getIntermediateResults().values().stream()
                        .anyMatch(v -> v.contains("Error")));
        System.out.println("Final Answer:\n" + result4.getFinalResponse());
    }

    private static Map<String, Tool> createToolRegistry() {
        Map<String, Tool> tools = new HashMap<>();

        // 数据分析工具
        tools.put("calculator", new Tool() {
            @Override
            public String getName() { return "calculator"; }

            @Override
            public String getDescription() {
                return "Calculate mathematical expressions. Input: expression like 'sum([1,2,3])', 'avg([1,2,3])', 'max([1,2,3])'";
            }

            @Override
            public ToolResult execute(String input) {
                try {
                    String lower = input.toLowerCase();
                    String result;

                    if (lower.startsWith("sum")) {
                        String array = extractArray(lower);
                        double sum = parseDoubleArray(array);
                        result = String.valueOf(sum);
                    } else if (lower.startsWith("avg")) {
                        String array = extractArray(lower);
                        double avg = parseDoubleArray(array) / 3.0;
                        result = String.valueOf(avg);
                    } else if (lower.startsWith("max")) {
                        String array = extractArray(lower);
                        double max = parseMax(array);
                        result = String.valueOf(max);
                    } else {
                        // 使用 JS 计算
                        Object eval = new ScriptEngineManager()
                                .getEngineByName("js").eval(input);
                        result = String.valueOf(eval);
                    }

                    return ToolResult.success(getName(), input, result);
                } catch (Exception e) {
                    return ToolResult.failure(getName(), input, e.getMessage());
                }
            }

            private String extractArray(String input) {
                int start = input.indexOf("[");
                int end = input.indexOf("]");
                return input.substring(start, end + 1);
            }

            private double parseDoubleArray(String array) {
                String nums = array.replace("[", "").replace("]", "");
                String[] parts = nums.split(",");
                double sum = 0;
                for (String p : parts) {
                    sum += Double.parseDouble(p.trim());
                }
                return sum;
            }

            private double parseMax(String array) {
                String nums = array.replace("[", "").replace("]", "");
                String[] parts = nums.split(",");
                double max = Double.MIN_VALUE;
                for (String p : parts) {
                    max = Math.max(max, Double.parseDouble(p.trim()));
                }
                return max;
            }
        });

        // 搜索工具
        tools.put("search", new Tool() {
            @Override
            public String getName() { return "search"; }

            @Override
            public String getDescription() {
                return "Search the web for information. Input: search query";
            }

            @Override
            public ToolResult execute(String input) {
                // 模拟搜索
                return ToolResult.success(getName(), input,
                        "Search results for '" + input + "': Found 1,234,567 results.");
            }
        });

        // 知识库查询
        tools.put("knowledge_base", new Tool() {
            @Override
            public String getName() { return "knowledge_base"; }

            @Override
            public String getDescription() {
                return "Query a knowledge base for facts. Input: topic name";
            }

            @Override
            public ToolResult execute(String input) {
                // 模拟知识库
                Map<String, String> knowledge = Map.of(
                        "tokyo", "Tokyo is the capital of Japan with a population of about 14 million.",
                        "hospital", "A hospital typically serves about 10,000 people in urban areas."
                );

                String key = input.toLowerCase().trim();
                if (knowledge.containsKey(key)) {
                    return ToolResult.success(getName(), input, knowledge.get(key));
                }
                return ToolResult.failure(getName(), input, "No information found for: " + input);
            }
        });

        // 格式化工具
        tools.put("formatter", new Tool() {
            @Override
            public String getName() { return "formatter"; }

            @Override
            public String getDescription() {
                return "Format data into a nice presentation. Input: data to format";
            }

            @Override
            public ToolResult execute(String input) {
                return ToolResult.success(getName(), input,
                        "Formatted:\n```\n" + input + "\n```");
            }
        });

        return tools;
    }

    private static void printIntermediateResults(ReActState state) {
        System.out.println("\nIntermediate Results:");
        for (Map.Entry<String, String> entry : state.getIntermediateResults().entrySet()) {
            System.out.println("  [" + entry.getKey() + "]: " + entry.getValue());
        }
    }
}
