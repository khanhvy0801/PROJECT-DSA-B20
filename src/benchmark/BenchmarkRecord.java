package benchmark;

// one row in the result table
public class BenchmarkRecord {
    public String method;
    public int m, n, p;
    public long budgetBytes;
    public int blockSize;
    public double medianMillis;
    public long scratchPeakBytes;
    public long trafficElements;
    public boolean correct;
}
