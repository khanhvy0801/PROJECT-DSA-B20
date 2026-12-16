package memory;

//Calculates the largest square tile that fits in the scratch-memory budget.
 // Three double buffers (A, B and C) are used, so a tile needs 3*b*b*8 bytes.
public final class BlockSizeCalculator {
    private BlockSizeCalculator() { }

    //Returns the largest b >= 1 satisfying bytesNeeded(b) <= budgetBytes.
     //Returns 0 when even a 1x1 tile (24 bytes) cannot fit
    public static int compute(long budgetBytes) {
        if (budgetBytes < bytesNeeded(1)) return 0;

        // The square-root estimate is corrected with integer-safe checks to
        // avoid floating-point rounding at exact budget boundaries.
        long estimate = (long) Math.sqrt((double) budgetBytes
                / (3.0 * 8.0));
        if (estimate > Integer.MAX_VALUE) estimate = Integer.MAX_VALUE;
        int b = (int) Math.max(1L, estimate);

        while (b > 0 && bytesNeeded(b) > budgetBytes) b--;
        while (b < Integer.MAX_VALUE && bytesNeeded((long) b + 1L) <= budgetBytes) b++;
        return b;
    }

    // Number of bytes required by three b-by-b double buffers. 
    public static long bytesNeeded(int b) {
        if (b < 0) throw new IllegalArgumentException("block size must not be negative");
        return bytesNeeded((long) b);
    }

    private static long bytesNeeded(long b) {
        try {
            return Math.multiplyExact(24L, Math.multiplyExact(b, b));
        } catch (ArithmeticException ex) {
            return Long.MAX_VALUE;
        }
    }
}
