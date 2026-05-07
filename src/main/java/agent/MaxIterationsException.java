package agent;

/**
 * Exception thrown when ReAct agent reaches maximum iterations without producing a final answer.
 */
public class MaxIterationsException extends RuntimeException {

    private final int maxIterations;
    private final int iterationsReached;
    private final String partialResult;

    public MaxIterationsException(int maxIterations, int iterationsReached, String partialResult) {
        super(String.format(
            "ReAct agent reached maximum iterations (%d) without producing a final answer. " +
            "Iterations executed: %d",
            maxIterations, iterationsReached
        ));
        this.maxIterations = maxIterations;
        this.iterationsReached = iterationsReached;
        this.partialResult = partialResult;
    }

    public int getMaxIterations() {
        return maxIterations;
    }

    public int getIterationsReached() {
        return iterationsReached;
    }

    public String getPartialResult() {
        return partialResult;
    }
}
