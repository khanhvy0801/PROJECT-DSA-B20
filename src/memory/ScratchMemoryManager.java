package memory;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import model.Matrix;

//Tracks temporary double[] buffers and enforces a strict scratch-memory budget. 
public final class ScratchMemoryManager {
    private final long budgetBytes;
    private long currentBytes;
    private long peakBytes;
    private final Set<double[]> activeBuffers =
            Collections.newSetFromMap(new IdentityHashMap<double[], Boolean>());

    public ScratchMemoryManager(long budgetBytes) {
        if (budgetBytes < 0) {
            throw new IllegalArgumentException("Scratch budget must not be negative");
        }
        this.budgetBytes = budgetBytes;
    }

    public synchronized double[] allocate(int elements) {
        if (elements < 0) throw new IllegalArgumentException("Buffer size must not be negative");
        long needed = Math.multiplyExact((long) elements, (long) Matrix.BYTES_PER_ELEMENT);
        if (needed > budgetBytes - currentBytes) {
            throw new IllegalStateException("Scratch budget exceeded: requested " + needed
                    + " bytes, current " + currentBytes + " bytes, budget " + budgetBytes + " bytes");
        }

        // Allocate before updating accounting so an OutOfMemoryError cannot corrupt the counters.
        double[] buffer = new double[elements];
        activeBuffers.add(buffer);
        currentBytes += needed;
        peakBytes = Math.max(peakBytes, currentBytes);
        return buffer;
    }

    //Releases a buffer previously returned by this manager. 
    public synchronized void release(double[] buffer) {
        if (buffer == null) throw new IllegalArgumentException("Buffer must not be null");
        if (!activeBuffers.remove(buffer)) {
            throw new IllegalArgumentException("Buffer was not allocated by this manager or was already released");
        }
        currentBytes -= Math.multiplyExact((long) buffer.length,
                (long) Matrix.BYTES_PER_ELEMENT);
    }

    public synchronized long currentBytes() { return currentBytes; }
    public synchronized long peakBytes() { return peakBytes; }
    public long budgetBytes() { return budgetBytes; }
    public synchronized long remainingBytes() { return budgetBytes - currentBytes; }
}
