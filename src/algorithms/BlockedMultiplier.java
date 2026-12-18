package algorithms;

import memory.BlockSizeCalculator;
import memory.ScratchMemoryManager;
import memory.TrafficCounter;
import model.Matrix;
import model.MatrixUtils;
import model.ProgressListener;
import model.Result;

//Matrix multiplication using cache-friendly square tiles and budgeted scratch buffers. 
public final class BlockedMultiplier implements MatrixMultiplier {
    // A Java array is indexed by int, so a square tile must fit in one int-sized array.
    private static final int MAX_TILE_DIMENSION = (int) Math.sqrt(Integer.MAX_VALUE);
    private final int forcedBlockSize;

    //Selects the largest block size that fits the runtime scratch budget. 
    public BlockedMultiplier() {
        this(0);
    }

    // Forces a block size (for controlled experiments); the runtime budget is still enforced
    public BlockedMultiplier(int forcedBlockSize) {
        if (forcedBlockSize < 0) {
            throw new IllegalArgumentException("Forced block size must be positive");
        }
        this.forcedBlockSize = forcedBlockSize;
    }

    @Override
    public String name() { return "Blocked (tiled)"; }

    @Override
    public Result multiply(Matrix a, Matrix b, long scratchBudgetBytes, ProgressListener listener) {
        MatrixUtils.requireCompatible(a, b);
        if (scratchBudgetBytes < 0) {
            throw new IllegalArgumentException("Scratch budget must not be negative");
        }
        if (listener == null) listener = ProgressListener.NONE;

        final int m = a.rows;
        final int n = a.cols;
        final int p = b.cols;

        int selectedBlockSize;
        if (forcedBlockSize > 0) {
            selectedBlockSize = forcedBlockSize;
        } else {
            selectedBlockSize = BlockSizeCalculator.compute(scratchBudgetBytes);
        }
        if (selectedBlockSize == 0) {
            throw new IllegalArgumentException("Scratch budget too small: need at least 24 bytes");
        }

        // No useful tile can exceed the largest matrix dimension.
        final int blockSize = Math.min(selectedBlockSize,
                Math.min(MAX_TILE_DIMENSION, Math.max(m, Math.max(n, p))));
        final int tileElements = Math.multiplyExact(blockSize, blockSize);
        final ScratchMemoryManager memory = new ScratchMemoryManager(scratchBudgetBytes);
        final double[] aTile = memory.allocate(tileElements);
        final double[] bTile = memory.allocate(tileElements);
        final double[] cTile = memory.allocate(tileElements);

        final Matrix c = new Matrix(m, p);
        final double[] ad = a.data;
        final double[] bd = b.data;
        final double[] cd = c.data;
        final TrafficCounter traffic = new TrafficCounter();

        long start = System.nanoTime();
        for (int ii = 0; ii < m; ii += blockSize) {
            int iEnd = Math.min(ii + blockSize, m);
            int height = iEnd - ii;

            for (int jj = 0; jj < p; jj += blockSize) {
                int jEnd = Math.min(jj + blockSize, p);
                int width = jEnd - jj;

                // Clear this output tile exactly once; partial sums must survive every kk tile.
                for (int i = 0; i < height; i++) {
                    int rowOffset = i * width;
                    for (int j = 0; j < width; j++) cTile[rowOffset + j] = 0.0;
                }

                for (int kk = 0; kk < n; kk += blockSize) {
                    int kEnd = Math.min(kk + blockSize, n);
                    int inner = kEnd - kk;

                    // Pack A[ii:iEnd, kk:kEnd] as height x inner.
                    for (int i = 0; i < height; i++) {
                        int source = (ii + i) * n + kk;
                        int target = i * inner;
                        System.arraycopy(ad, source, aTile, target, inner);
                    }
                    traffic.add((long) height * inner);

                    // Pack B[kk:kEnd, jj:jEnd] as inner x width.
                    for (int k = 0; k < inner; k++) {
                        int source = (kk + k) * p + jj;
                        int target = k * width;
                        System.arraycopy(bd, source, bTile, target, width);
                    }
                    traffic.add((long) inner * width);

                    // i-k-j order keeps B and C accesses contiguous along their rows.
                    for (int i = 0; i < height; i++) {
                        int aRow = i * inner;
                        int cRow = i * width;
                        for (int k = 0; k < inner; k++) {
                            double aValue = aTile[aRow + k];
                            int bRow = k * width;
                            for (int j = 0; j < width; j++) {
                                cTile[cRow + j] += aValue * bTile[bRow + j];
                            }
                        }
                    }
                }

                // Write the completed C tile to the output matrix.
                for (int i = 0; i < height; i++) {
                    int source = i * width;
                    int target = (ii + i) * p + jj;
                    System.arraycopy(cTile, source, cd, target, width);
                }
                traffic.add((long) height * width);
                listener.onRegionComputed(ii, iEnd, jj, jEnd);
            }
        }
        long elapsed = System.nanoTime() - start;

        long scratchPeak = memory.peakBytes();
        // Release all temporary buffers after recording the peak usage.
        memory.release(cTile);
        memory.release(bTile);
        memory.release(aTile);

        return new Result(c, elapsed, scratchPeak, blockSize, traffic.total(), true);
    }
}
