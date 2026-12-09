package model;

public final class Result {
    public final Matrix c;
    public final long elapsedNanos;
    public final long scratchPeakBytes;
    public final int blockSize;
    public final long trafficElements;
    public final boolean correct;

    public Result(Matrix c, long elapsedNanos, long scratchPeakBytes,
                  int blockSize, long trafficElements, boolean correct) {
        this.c = c;
        this.elapsedNanos = elapsedNanos;
        this.scratchPeakBytes = scratchPeakBytes;
        this.blockSize = blockSize;
        this.trafficElements = trafficElements;
        this.correct = correct;
    }

    public Result withCorrect(boolean ok) {
        return new Result(c, elapsedNanos, scratchPeakBytes, blockSize, trafficElements, ok);
    }
}
