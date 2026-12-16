package memory;

// Counts element transfers between matrix storage and the scratch tiles.
 // This is the project's agreed analytical traffic model, not a hardware counter.
 
public final class TrafficCounter {
    private long total;

    public void add(long elements) {
        if (elements < 0) throw new IllegalArgumentException("traffic increment must not be negative");
        total = Math.addExact(total, elements);
    }

    public long total() { return total; }
    public void reset() { total = 0L; }

    // Naive model: one A and one B read per multiply-add, plus one C write. 
    public static long naiveTraffic(int m, int n, int p) {
        requirePositiveDimensions(m, n, p);
        return Math.addExact(Math.multiplyExact(2L, Math.multiplyExact((long) m,
                Math.multiplyExact((long) n, p))), Math.multiplyExact((long) m, p));
    }

    // Blocked model agreed by the project: A and B tile copies plus final C writes. 
    public static long blockedTraffic(int m, int n, int p, int b) {
        requirePositiveDimensions(m, n, p);
        if (b <= 0) throw new IllegalArgumentException("block size must be positive");
        long pTiles = ceilDiv(p, b);
        long mTiles = ceilDiv(m, b);
        long aTransfers = Math.multiplyExact(Math.multiplyExact((long) m, n), pTiles);
        long bTransfers = Math.multiplyExact(Math.multiplyExact((long) n, p), mTiles);
        long cWrites = Math.multiplyExact((long) m, p);
        return Math.addExact(Math.addExact(aTransfers, bTransfers), cWrites);
    }

    private static long ceilDiv(long value, long divisor) {
        return value / divisor + (value % divisor == 0 ? 0 : 1);
    }

    private static void requirePositiveDimensions(int m, int n, int p) {
        if (m <= 0 || n <= 0 || p <= 0)
            throw new IllegalArgumentException("matrix dimensions must be positive");
    }
}

