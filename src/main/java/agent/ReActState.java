package agent;

import tool.ToolCall;
import tool.ToolResult;

import java.util.*;

/**
 * ReAct agent state maintained across iterations.
 * Thread-unsafe, single-threaded usage only.
 */
public class ReActState {

    private final List<Message> messages;
    private final List<ToolCall> toolCallChain;
    private final StringBuilder observationLog;
    private int iterationCount;
    private String finalAnswer;

    public ReActState() {
        this.messages = new ArrayList<>();
        this.toolCallChain = new ArrayList<>();
        this.observationLog = new StringBuilder();
        this.iterationCount = 0;
        this.finalAnswer = null;
    }

    /**
     * Add a user message.
     */
    public void addUserMessage(String content) {
        messages.add(new Message(MessageRole.USER, content));
    }

    /**
     * Add an assistant message (model output).
     */
    public void addAssistantMessage(String content) {
        messages.add(new Message(MessageRole.ASSISTANT, content));
    }

    /**
     * Add a system message.
     */
    public void addSystemMessage(String content) {
        messages.add(new Message(MessageRole.SYSTEM, content));
    }

    /**
     * Add a tool call to the chain.
     */
    public ToolCall addToolCall(String toolName, Map<String, Object> params, int seq) {
        ToolCall call = ToolCall.pending(toolName, params, seq);
        toolCallChain.add(call);
        return call;
    }

    /**
     * Update a tool call with its result.
     */
    public void completeToolCall(ToolCall call, ToolResult result) {
        // Find and replace in chain
        for (int i = toolCallChain.size() - 1; i >= 0; i--) {
            if (toolCallChain.get(i).getSequenceNumber() == call.getSequenceNumber()) {
                ToolCall completed = ToolCall.completed(
                    call.getToolName(),
                    call.getParameters(),
                    result,
                    call.getSequenceNumber()
                );
                toolCallChain.set(i, completed);
                
                // Add observation to log
                if (result.isSuccess()) {
                    appendObservation("Tool '" + call.getToolName() + "' returned: " + result.getOutput().orElse("null"));
                } else {
                    appendObservation("Tool '" + call.getToolName() + "' FAILED: " + result.getError().orElse("unknown error"));
                }
                break;
            }
        }
    }

    /**
     * Increment iteration counter.
     */
    public void incrementIteration() {
        iterationCount++;
    }

    /**
     * Set the final answer.
     */
    public void setFinalAnswer(String answer) {
        this.finalAnswer = answer;
    }

    /**
     * Append to observation log.
     */
    public void appendObservation(String observation) {
        if (observation != null && !observation.isBlank()) {
            observationLog.append("Observation: ").append(observation).append("\n");
        }
    }

    // Getters

    public List<Message> getMessages() {
        return new ArrayList<>(messages);
    }

    public List<ToolCall> getToolCallChain() {
        return new ArrayList<>(toolCallChain);
    }

    public String getObservationLog() {
        return observationLog.toString();
    }

    public int getIterationCount() {
        return iterationCount;
    }

    public Optional<String> getFinalAnswer() {
        return Optional.ofNullable(finalAnswer);
    }

    /**
     * Build full context for LLM prompt.
     * Includes conversation history and tool execution results.
     */
    public String buildContext() {
        StringBuilder sb = new StringBuilder();
        
        // Add conversation history
        for (Message msg : messages) {
            sb.append(msg.role().label()).append(": ").append(msg.content()).append("\n\n");
        }
        
        // Add tool observations
        if (!observationLog.isEmpty()) {
            sb.append("---\n");
            sb.append(observationLog);
            sb.append("---\n");
        }
        
        return sb.toString();
    }

    /**
     * Build a summary of tool calls made so far.
     */
    public String buildToolSummary() {
        if (toolCallChain.isEmpty()) {
            return "No tools called yet.";
        }
        
        StringBuilder sb = new StringBuilder("Tools executed:\n");
        for (ToolCall call : toolCallChain) {
            sb.append("  ").append(call).append("\n");
        }
        return sb.toString();
    }

    public enum MessageRole {
        USER("User"),
        ASSISTANT("Assistant"),
        SYSTEM("System"),
        TOOL("Tool");

        private final String label;

        MessageRole(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public record Message(MessageRole role, String content) {}
}
