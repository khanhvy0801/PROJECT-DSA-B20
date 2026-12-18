package memory;

import model.Matrix;

//Calculates a square tile size that fits three double-precision tiles in scratch memory. */
public final class BlockSizeCalculator {
    public static final int TILES = 3;

    private BlockSizeCalculator() { }
     //Returns the largest positive block size b for which three b-by-b double
     //buffers fit in the supplied budget. Returns 0 when even a 1x1 tile set
     // (24 bytes) cannot fit
    public static int compute(long budgetBytes) {
        if (budgetBytes < 0) {
            throw new IllegalArgumentException("Scratch budget must not be negative");
        }
        if (budgetBytes < bytesNeeded(1)) return 0;

        // Divide first to avoid overflow in TILES * elementSize.
        long maxElementsPerTile = budgetBytes / (TILES * (long) Matrix.BYTES_PER_ELEMENT);
        int blockSize = (int) Math.min(Integer.MAX_VALUE, Math.sqrt(maxElementsPerTile));

        // Correct any floating-point rounding at the boundary.
        while (blockSize < Integer.MAX_VALUE && bytesNeeded((long) blockSize + 1) <= budgetBytes) {
            blockSize++;
        }
        while (blockSize > 0 && bytesNeeded(blockSize) > budgetBytes) {
            blockSize--;
        }
        return blockSize;
    }

    //Returns 3 * b * b * 8 bytes, using checked long arithmetic.
    public static long bytesNeeded(int b) {
        if (b < 0) throw new IllegalArgumentException("Block size must not be negative");
        return bytesNeeded((long) b);
    }

    private static long bytesNeeded(long b) {
        return Math.multiplyExact(Math.multiplyExact((long) TILES, b * b),
                (long) Matrix.BYTES_PER_ELEMENT);
    }
}

