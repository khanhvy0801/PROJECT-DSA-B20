package memory;

import java.util.IdentityHashMap;
import java.util.Map;

// Tracks only temporary working buffers; the input and output matrices are storage
 // and deliberately do not count against this budget.

public final class ScratchMemoryManager {
    private final long budgetBytes;
    private long currentBytes;
    private long peakBytes;
    private final Map<double[], Boolean> active = new IdentityHashMap<>();

    public ScratchMemoryManager(long budgetBytes) {
        if (budgetBytes < 0) throw new IllegalArgumentException("scratch budget must not be negative");
        this.budgetBytes = budgetBytes;
    }

    public synchronized double[] allocate(int elements) {
        if (elements < 0) throw new IllegalArgumentException("elements must not be negative");
        final long needed;
        try {
            needed = Math.multiplyExact((long) elements, 8L);
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException("Requested scratch allocation is too large", ex);
        }
        if (needed > budgetBytes - currentBytes) {
            throw new IllegalStateException("Scratch budget exceeded: need " + needed
                    + " bytes, current " + currentBytes + " bytes, budget " + budgetBytes + " bytes");
        }

        double[] buffer = new double[elements];
        active.put(buffer, Boolean.TRUE);
        currentBytes += needed;
        peakBytes = Math.max(peakBytes, currentBytes);
        return buffer;
    }

    //Releases a buffer previously returned by this manager.
    public synchronized void release(double[] buffer) {
        if (buffer == null) throw new IllegalArgumentException("buffer must not be null");
        if (active.remove(buffer) == null)
            throw new IllegalArgumentException("Buffer was not allocated by this manager or was already released");
        currentBytes -= (long) buffer.length * 8L;
    }

    public synchronized long currentBytes() { return currentBytes; }
    public synchronized long peakBytes() { return peakBytes; }
    public long budgetBytes() { return budgetBytes; }
    public synchronized long remainingBytes() { return budgetBytes - currentBytes; }
}
