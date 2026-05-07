package tool;

import java.util.Map;

/**
 * Tool interface for ReAct agent.
 * Each tool has a name, description, and execution logic.
 */
public interface Tool {

    /**
     * @return Unique name of the tool
     */
    String getName();

    /**
     * @return Human-readable description of what the tool does
     */
    String getDescription();

    /**
     * Execute the tool with given parameters.
     *
     * @param params Tool input parameters
     * @return Tool execution result
     * @throws ToolExecutionException if execution fails
     */
    ToolResult execute(Map<String, Object> params) throws ToolExecutionException;
}
