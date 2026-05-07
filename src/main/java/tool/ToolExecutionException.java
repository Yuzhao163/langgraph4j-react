package tool;

/**
 * Exception thrown when a tool fails to execute.
 */
public class ToolExecutionException extends RuntimeException {

    private final String toolName;
    private final Object inputParameters;

    public ToolExecutionException(String message, String toolName, Object inputParameters) {
        super(message);
        this.toolName = toolName;
        this.inputParameters = inputParameters;
    }

    public ToolExecutionException(String message, Throwable cause, String toolName, Object inputParameters) {
        super(message, cause);
        this.toolName = toolName;
        this.inputParameters = inputParameters;
    }

    public String getToolName() {
        return toolName;
    }

    public Object getInputParameters() {
        return inputParameters;
    }

    @Override
    public String toString() {
        return "ToolExecutionException{tool='" + toolName + "', message='" + getMessage() + "'}";
    }
}
