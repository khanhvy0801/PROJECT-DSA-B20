package memory;

public final class TrafficCounter {
    public static long naiveTraffic(int m, int n, int p) {
        return 2L * m * n * p + (long) m * p;
    }
    public static long blockedTraffic(int m, int n, int p, int bs) {
        long pBlocks = (p + bs - 1L) / bs;
        long mBlocks = (m + bs - 1L) / bs;
        return pBlocks * m * n + mBlocks * (long) n * p + (long) m * p;
    }
}