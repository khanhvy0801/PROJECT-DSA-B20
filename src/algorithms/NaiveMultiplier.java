package algorithms;

import memory.TrafficCounter;
import model.Matrix;
import model.MatrixUtils;
import model.ProgressListener;
import model.Result;

public class NaiveMultiplier implements MatrixMultiplier {
    public String name() { return "Naive i-j-k"; }

    public Result multiply(Matrix a, Matrix b, long scratchBudgetBytes, ProgressListener listener) {
        MatrixUtils.requireCompatible(a, b);
        if (listener == null) listener = ProgressListener.NONE;

        int m = a.rows, n = a.cols, p = b.cols;
        Matrix c = new Matrix(m, p);
        double[] ad = a.data, bd = b.data, cd = c.data;

        boolean report = listener != ProgressListener.NONE;
        boolean perCell = report && (long) m * p <= 256;   // small matrix: report each cell
        boolean perRow = report && !perCell;               // large matrix: report row by row

        long start = System.nanoTime();
        for (int i = 0; i < m; i++) {
            for (int j = 0; j < p; j++) {
                double sum = 0;
                for (int k = 0; k < n; k++)
                    sum += ad[i * n + k] * bd[k * p + j];
                cd[i * p + j] = sum;
                if (perCell) listener.onRegionComputed(i, i + 1, j, j + 1);
            }
            if (perRow) listener.onRegionComputed(i, i + 1, 0, p);
        }
        long elapsed = System.nanoTime() - start;

        return new Result(c, elapsed, 0, 0, TrafficCounter.naiveTraffic(m, n, p), true);
    }
}
