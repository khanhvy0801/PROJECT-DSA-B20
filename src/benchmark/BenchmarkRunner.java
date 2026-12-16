package benchmark;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import algorithms.MatrixMultiplier;
import algorithms.NaiveMultiplier;
import model.Matrix;
import model.MatrixUtils;
import model.ProgressListener;
import model.Result;

public class BenchmarkRunner {
    private int warmups;
    private int runs;

    // we add every checksum here so the JVM cannot skip the multiplication
    private double sink = 0;

    public BenchmarkRunner(int warmups, int runs) {
        if (warmups < 0 || runs <= 0)
            throw new IllegalArgumentException("warmups must be >= 0 and runs must be > 0");
        this.warmups = warmups;
        this.runs = runs;
    }

    public BenchmarkRecord measure(MatrixMultiplier method, Matrix a, Matrix b,
                                   long budgetBytes, Matrix reference) {
        if (reference == null)
            reference = computeReference(a, b);

        // warm up first, these results are not timed
        for (int i = 0; i < warmups; i++) {
            Result r = method.multiply(a, b, budgetBytes, ProgressListener.NONE);
            sink += MatrixUtils.checksum(r.c);
        }

        double[] times = new double[runs];
        boolean correct = true;
        Result last = null;
        for (int i = 0; i < runs; i++) {
            last = method.multiply(a, b, budgetBytes, ProgressListener.NONE);
            times[i] = last.elapsedNanos / 1_000_000.0;
            sink += MatrixUtils.checksum(last.c);
            if (!MatrixUtils.equalsWithTolerance(last.c, reference, 0))
                correct = false;
        }

        BenchmarkRecord record = new BenchmarkRecord();
        record.method = method.name();
        record.m = a.rows;
        record.n = a.cols;
        record.p = b.cols;
        record.budgetBytes = budgetBytes;
        record.blockSize = last.blockSize;
        record.medianMillis = median(times);
        record.scratchPeakBytes = last.scratchPeakBytes;
        record.trafficElements = last.trafficElements;
        record.correct = correct;
        return record;
    }

    // run all methods on the same input
    public List<BenchmarkRecord> compare(List<MatrixMultiplier> methods, Matrix a, Matrix b,
                                         long budgetBytes) {
        Matrix reference = computeReference(a, b);
        List<BenchmarkRecord> records = new ArrayList<>();
        for (MatrixMultiplier method : methods) {
            records.add(measure(method, a, b, budgetBytes, reference));
        }
        return records;
    }

    private Matrix computeReference(Matrix a, Matrix b) {
        return new NaiveMultiplier().multiply(a, b, 0, ProgressListener.NONE).c;
    }

    public double getSink() {
        return sink;
    }

    public static double median(double[] values) {
        if (values == null || values.length == 0)
            throw new IllegalArgumentException("values must not be empty");

        double[] sorted = values.clone();
        Arrays.sort(sorted);

        int mid = sorted.length / 2;
        if (sorted.length % 2 == 1)
            return sorted[mid];
        return (sorted[mid - 1] + sorted[mid]) / 2.0;
    }
}
