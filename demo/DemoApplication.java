package com.react.demo;

import com.react.agent.ReActAgent;
import com.react.state.ReActState;
import com.react.tool.Tool;
import com.react.tool.ToolResult;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.openai.OpenAiChatModel;

/**
 * 基础 Demo：展示 ReAct Agent 的基本用法
 */
public class DemoApplication {

    public static void main(String[] args) {
        // 创建 LLM 模型（需要设置 API_KEY）
        ChatLanguageModel model = OpenAiChatModel.builder()
                .apiKey(System.getenv("OPENAI_API_KEY"))
                .modelName("gpt-4")
                .temperature(0.7)
                .build();

        // 定义工具
        Tool calculatorTool = new CalculatorTool();
        Tool searchTool = new SearchTool();
        Tool weatherTool = new WeatherTool();

        // 创建 ReAct Agent
        ReActAgent agent = ReActAgent.builder()
                .model(model)
                .tools(calculatorTool, searchTool, weatherTool)
                .maxIterations(10)
                .systemPrompt("You are a helpful AI assistant that can use tools to answer questions.")
                .build();

        // 示例问题
        String question = "What is the weather in Beijing and what is 123 * 456?";

        System.out.println("Question: " + question);
        System.out.println("Starting ReAct reasoning...\n");

        // 执行推理
        ReActState result = agent.run(question);

        // 输出结果
        System.out.println("\n========== RESULT ==========");
        System.out.println("Iterations: " + result.getIterationCount());
        System.out.println("Tool Calls: " + result.getToolCalls().size());
        System.out.println("Final Answer: " + result.getFinalResponse());
        System.out.println("===========================");
    }

    // ===== 工具实现 =====

    static class CalculatorTool implements Tool {
        @Override
        public String getName() { return "calculator"; }

        @Override
        public String getDescription() {
            return "Calculate a mathematical expression. Input: expression like '2+2', '10*5', '100/4'";
        }

        @Override
        public ToolResult execute(String input) {
            try {
                double result = new ScriptEngineManager()
                        .getEngineByName("js").eval(input);
                return ToolResult.success(getName(), input, String.valueOf(result));
            } catch (Exception e) {
                return ToolResult.failure(getName(), input, e.getMessage());
            }
        }
    }

    static class SearchTool implements Tool {
        @Override
        public String getName() { return "search"; }

        @Override
        public String getDescription() {
            return "Search the web for information. Input: search query";
        }

        @Override
        public ToolResult execute(String input) {
            // 模拟搜索结果
            return ToolResult.success(getName(), input,
                    "Search results for '" + input + "': This is a simulated search result.");
        }
    }

    static class WeatherTool implements Tool {
        @Override
        public String getName() { return "weather"; }

        @Override
        public String getDescription() {
            return "Get weather information for a city. Input: city name";
        }

        @Override
        public ToolResult execute(String input) {
            // 模拟天气查询
            return ToolResult.success(getName(), input,
                    "Weather in " + input + ": Sunny, 25°C, Humidity: 60%");
        }
    }
}
