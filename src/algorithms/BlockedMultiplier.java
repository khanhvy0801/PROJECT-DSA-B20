package algorithms;


import java.util.Arrays;

import memory.BlockSizeCalculator;
import memory.ScratchMemoryManager;
import memory.TrafficCounter;
import model.Matrix;
import model.MatrixUtils;
import model.ProgressListener;
import model.Result;

// Cache-friendly matrix multiplication using three scratch tiles
public final class BlockedMultiplier implements MatrixMultiplier {
    private final int forcedBlockSize;

    // Chooses the largest block size that fits the supplied budget. 
    public BlockedMultiplier() { this(0); }

    // Forces a block size for controlled experiments. The budget is still enforced. 
    public BlockedMultiplier(int forcedBlockSize) {
        if (forcedBlockSize < 0)
            throw new IllegalArgumentException("forced block size must not be negative");
        this.forcedBlockSize = forcedBlockSize;
    }

    @Override
    public String name() { return "Blocked (tiled)"; }

    @Override
    public Result multiply(Matrix a, Matrix b, long scratchBudgetBytes, ProgressListener listener) {
        MatrixUtils.requireCompatible(a, b);
        if (scratchBudgetBytes < 0)
            throw new IllegalArgumentException("scratch budget must not be negative");
        if (listener == null) listener = ProgressListener.NONE;

        final int m = a.rows, n = a.cols, p = b.cols;
        int tileSize = forcedBlockSize > 0
                ? forcedBlockSize : BlockSizeCalculator.compute(scratchBudgetBytes);
        if (tileSize <= 0)
            throw new IllegalArgumentException("Scratch budget too small: need at least 24 bytes");

        // Avoid allocating tiles larger than the largest matrix dimension.
        tileSize = Math.min(tileSize, Math.max(m, Math.max(n, p)));
        long requiredBytes = BlockSizeCalculator.bytesNeeded(tileSize);
        if (requiredBytes > scratchBudgetBytes) {
            throw new IllegalArgumentException("Scratch budget too small: block size "
                    + tileSize + " needs " + requiredBytes + " bytes, budget is "
                    + scratchBudgetBytes + " bytes");
        }

        ScratchMemoryManager manager = new ScratchMemoryManager(scratchBudgetBytes);
        int tileElements = Math.multiplyExact(tileSize, tileSize);
        double[] aTile = manager.allocate(tileElements);
        double[] bTile = null;
        double[] cTile = null;
        try {
            bTile = manager.allocate(tileElements);
            cTile = manager.allocate(tileElements);
            Matrix c = new Matrix(m, p); // Output storage is not scratch.
            TrafficCounter traffic = new TrafficCounter();
            double[] ad = a.data, bd = b.data, cd = c.data;

            // Allocation is excluded from the measured algorithm time, consistently
            // with the project specification.
            long start = System.nanoTime();
            for (int ii = 0; ii < m; ii += tileSize) {
                int iEnd = Math.min(ii + tileSize, m);
                int h = iEnd - ii;
                for (int jj = 0; jj < p; jj += tileSize) {
                    int jEnd = Math.min(jj + tileSize, p);
                    int w = jEnd - jj;

                    // Clear the active C tile exactly once for each (ii, jj).
                    for (int i = 0; i < h; i++)
                        Arrays.fill(cTile, i * tileSize, i * tileSize + w, 0.0);

                    for (int kk = 0; kk < n; kk += tileSize) {
                        int kEnd = Math.min(kk + tileSize, n);
                        int depth = kEnd - kk;

                        // Copy A[ii:iEnd, kk:kEnd] into aTile.
                        for (int i = 0; i < h; i++) {
                            System.arraycopy(ad, (ii + i) * n + kk,
                                    aTile, i * tileSize, depth);
                        }
                        traffic.add((long) h * depth);

                        // Copy B[kk:kEnd, jj:jEnd] into bTile.
                        for (int k = 0; k < depth; k++) {
                            System.arraycopy(bd, (kk + k) * p + jj,
                                    bTile, k * tileSize, w);
                        }
                        traffic.add((long) depth * w);

                        // Multiply the two tiles. j is the innermost loop so B and C
                        // are traversed contiguously in row-major storage.
                        for (int i = 0; i < h; i++) {
                            int aRow = i * tileSize;
                            int cRow = i * tileSize;
                            for (int k = 0; k < depth; k++) {
                                double av = aTile[aRow + k];
                                int bRow = k * tileSize;
                                for (int j = 0; j < w; j++)
                                    cTile[cRow + j] += av * bTile[bRow + j];
                            }
                        }
                    }

                    // Write the completed output tile to C storage.
                    for (int i = 0; i < h; i++) {
                        System.arraycopy(cTile, i * tileSize, cd,
                                (ii + i) * p + jj, w);
                    }
                    traffic.add((long) h * w);
                    listener.onRegionComputed(ii, iEnd, jj, jEnd);
                }
            }
            long elapsed = System.nanoTime() - start;
            return new Result(c, elapsed, manager.peakBytes(), tileSize,
                    traffic.total(), true);
        } finally {
            if (cTile != null) manager.release(cTile);
            if (bTile != null) manager.release(bTile);
            manager.release(aTile);
        }
    }
}
