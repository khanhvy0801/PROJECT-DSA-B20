package memory;

public final class TrafficCounter {
    // Rough estimate: each multiply-add operation reads one element from A and one element from B, and each cell in C is written to once.
    public static long naiveTraffic(int m, int n, int p) {
        return 2L * m * n * p + (long) m * p;
    }
}
