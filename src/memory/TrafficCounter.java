package memory;

public final class TrafficCounter {
    private long total;

    public void add(long elements) {
        if (elements < 0) throw new IllegalArgumentException("Traffic increment must not be negative");
        total = Math.addExact(total, elements);
    }

    public long total() { return total; }
    public void reset() { total = 0; }

    //Naive model: read A and B for every multiply-add, then write C once.
    public static long naiveTraffic(int m, int n, int p) {
        validateDimensions(m, n, p);
        long multiplyAdds = Math.multiplyExact(Math.multiplyExact((long) m, n), p);
        long outputElements = Math.multiplyExact((long) m, p);
        return Math.addExact(Math.multiplyExact(2L, multiplyAdds), outputElements);
    }

    // Blocked model: A is copied once per output-column tile, B once per
     //output-row tile, and each output element is written once.
     
    public static long blockedTraffic(int m, int n, int p, int b) {
        validateDimensions(m, n, p);
        if (b <= 0) throw new IllegalArgumentException("Block size must be positive");
        long rowTiles = ceilDiv(m, b);
        long colTiles = ceilDiv(p, b);
        long aCopies = Math.multiplyExact(Math.multiplyExact((long) m, n), colTiles);
        long bCopies = Math.multiplyExact(Math.multiplyExact((long) n, p), rowTiles);
        long outputElements = Math.multiplyExact((long) m, p);
        return Math.addExact(Math.addExact(aCopies, bCopies), outputElements);
    }

    private static long ceilDiv(int value, int divisor) {
        return ((long) value + divisor - 1L) / divisor;
    }

    private static void validateDimensions(int m, int n, int p) {
        if (m <= 0 || n <= 0 || p <= 0) {
            throw new IllegalArgumentException("Matrix dimensions must be positive");
        }
    }
}