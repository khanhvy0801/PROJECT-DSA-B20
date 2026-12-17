package algorithms;

import memory.TrafficCounter;
import model.Matrix;
import model.MatrixUtils;
import model.ProgressListener;
import model.Result;

import java.util.Arrays;

public class BlockedMultiplier implements MatrixMultiplier {
    public String name() { return "Blocked (tiled)"; }

    public static int chooseBlockSize(long budgetBytes, int m, int n, int p) {
        long elems = budgetBytes / Matrix.BYTES_PER_ELEMENT / 3;
        int bs = (int) Math.min(Math.sqrt((double) elems), Integer.MAX_VALUE);
        while (bs > 1 && (long) bs * bs > elems) bs--;
        bs = Math.max(1, bs);
        return Math.min(bs, Math.max(m, Math.max(n, p)));
    }

    public Result multiply(Matrix a, Matrix b, long scratchBudgetBytes, ProgressListener listener) {
        MatrixUtils.requireCompatible(a, b);
        if (listener == null) listener = ProgressListener.NONE;

        int m = a.rows, n = a.cols, p = b.cols;
        int bs = chooseBlockSize(scratchBudgetBytes, m, n, p);
        Matrix c = new Matrix(m, p);
        double[] ad = a.data, bd = b.data, cd = c.data;
        boolean report = listener != ProgressListener.NONE;

        long start = System.nanoTime();
        double[] ta = new double[bs * bs];   // tile of A  (bi x bk)
        double[] tb = new double[bs * bs];   // tile of B  (bk x bj)
        double[] tc = new double[bs * bs];   // tile of C  (bi x bj)
        long scratch = 3L * bs * bs * Matrix.BYTES_PER_ELEMENT;

        for (int ii = 0; ii < m; ii += bs) {
            int bi = Math.min(bs, m - ii);
            for (int jj = 0; jj < p; jj += bs) {
                int bj = Math.min(bs, p - jj);
                Arrays.fill(tc, 0, bi * bj, 0.0);
                for (int kk = 0; kk < n; kk += bs) {
                    int bk = Math.min(bs, n - kk);
                    for (int i = 0; i < bi; i++)
                        System.arraycopy(ad, (ii + i) * n + kk, ta, i * bk, bk);
                    for (int k = 0; k < bk; k++)
                        System.arraycopy(bd, (kk + k) * p + jj, tb, k * bj, bj);
                    for (int i = 0; i < bi; i++) {
                        int rc = i * bj;
                        for (int k = 0; k < bk; k++) {
                            double aik = ta[i * bk + k];
                            int rb = k * bj;
                            for (int j = 0; j < bj; j++)
                                tc[rc + j] += aik * tb[rb + j];
                        }
                    }
                }
                for (int i = 0; i < bi; i++)
                    System.arraycopy(tc, i * bj, cd, (ii + i) * p + jj, bj);
                if (report) listener.onRegionComputed(ii, ii + bi, jj, jj + bj);
            }
        }
        long elapsed = System.nanoTime() - start;

        return new Result(c, elapsed, scratch, bs, TrafficCounter.blockedTraffic(m, n, p, bs), true);
    }
}