package benchmark;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import algorithms.BlockedMultiplier;
import algorithms.MatrixMultiplier;
import algorithms.NaiveMultiplier;
import model.Matrix;
import model.MatrixUtils;

public class ExperimentSuite {
    private static final long KB = 1024;
    private static final long MB = 1024 * KB;

    private static final long SEED_A = 1;
    private static final long SEED_B = 2;

    private static final int WARMUPS = 3;
    private static final int RUNS = 7;

    public static void main(String[] args) {
        EnvironmentInfo.print();
        warmUpJvm();
        try {
            save("results/e1_growth.csv", runE1Growth());
            save("results/e2_shapes.csv", runE2Shapes());
            save("results/e3_block_size.csv", runE3BlockSize());
            save("results/e4_budget.csv", runE4Budget());
            save("results/e5_crossover.csv", runE5Crossover());
        } catch (IOException e) {
            System.out.println("Cannot write CSV file: " + e.getMessage());
            System.exit(1);
        }
    }

    // run both methods many times first, so the JIT has compiled them before E1
    private static void warmUpJvm() {
        BenchmarkRunner runner = new BenchmarkRunner(200, 1);
        runner.compare(bothMethods(), makeA(128, 128), makeB(128, 128), 64 * KB);
    }

    // E1: how does the time grow with n?
    public static List<BenchmarkRecord> runE1Growth() {
        BenchmarkRunner runner = new BenchmarkRunner(WARMUPS, RUNS);
        List<BenchmarkRecord> records = new ArrayList<>();
        int[] sizes = {64, 128, 256, 512};
        for (int size : sizes) {
            records.addAll(runner.compare(bothMethods(), makeA(size, size), makeB(size, size), 64 * KB));
        }
        return records;
    }

    // E2: does the shape matter?
    public static List<BenchmarkRecord> runE2Shapes() {
        BenchmarkRunner runner = new BenchmarkRunner(WARMUPS, RUNS);
        List<BenchmarkRecord> records = new ArrayList<>();
        int[][] shapes = { {512, 64, 512}, {64, 512, 64}, {512, 512, 1} };   // m, n, p
        for (int[] s : shapes) {
            records.addAll(runner.compare(bothMethods(), makeA(s[0], s[1]), makeB(s[1], s[2]), 64 * KB));
        }
        return records;
    }

    // E3: which block size is the best?
    public static List<BenchmarkRecord> runE3BlockSize() {
        BenchmarkRunner runner = new BenchmarkRunner(WARMUPS, RUNS);
        List<BenchmarkRecord> records = new ArrayList<>();
        Matrix a = makeA(512, 512);
        Matrix b = makeB(512, 512);
        int[] blockSizes = {8, 16, 32, 64, 128};
        for (int blockSize : blockSizes) {
            // 512 KB is enough for the largest block (3 * 128 * 128 * 8 bytes)
            records.add(runner.measure(new BlockedMultiplier(blockSize), a, b, 512 * KB, null));
        }
        return records;
    }

    // E4: what changes when we change the scratch budget?
    public static List<BenchmarkRecord> runE4Budget() {
        BenchmarkRunner runner = new BenchmarkRunner(WARMUPS, RUNS);
        List<BenchmarkRecord> records = new ArrayList<>();
        Matrix a = makeA(512, 512);
        Matrix b = makeB(512, 512);
        long[] budgets = {16 * KB, 64 * KB, 256 * KB, 512 * KB, 2 * MB, 8 * MB};
        for (long budget : budgets) {
            records.add(runner.measure(new BlockedMultiplier(), a, b, budget, null));
        }
        return records;
    }

    // E5: when is blocking slower than the naive method?
    public static List<BenchmarkRecord> runE5Crossover() {
        // small matrices run very fast, so we need many more runs to get a stable median
        BenchmarkRunner runner = new BenchmarkRunner(2000, 101);
        List<BenchmarkRecord> records = new ArrayList<>();
        int[] sizes = {4, 8, 16, 32, 64};
        int[] blockSizes = {1, 2, 4, 8};
        for (int size : sizes) {
            List<MatrixMultiplier> methods = new ArrayList<>();
            methods.add(new NaiveMultiplier());
            for (int blockSize : blockSizes) {
                // a block larger than the matrix is clamped, so it would repeat a row
                if (blockSize <= size)
                    methods.add(new BlockedMultiplier(blockSize));
            }
            records.addAll(runner.compare(methods, makeA(size, size), makeB(size, size), 64 * KB));
        }

        // larger sizes with the block size from the budget, to find the crossover point
        BenchmarkRunner largeRunner = new BenchmarkRunner(WARMUPS, RUNS);
        int[] largeSizes = {96, 128, 160, 192, 224, 256};
        for (int size : largeSizes) {
            records.addAll(largeRunner.compare(bothMethods(), makeA(size, size), makeB(size, size), 64 * KB));
        }
        return records;
    }

    private static List<MatrixMultiplier> bothMethods() {
        List<MatrixMultiplier> methods = new ArrayList<>();
        methods.add(new NaiveMultiplier());
        methods.add(new BlockedMultiplier());
        return methods;
    }

    private static Matrix makeA(int rows, int cols) {
        return MatrixUtils.randomInts(rows, cols, -10, 10, SEED_A);
    }

    private static Matrix makeB(int rows, int cols) {
        return MatrixUtils.randomInts(rows, cols, -10, 10, SEED_B);
    }

    private static void save(String path, List<BenchmarkRecord> records) throws IOException {
        CsvWriter.write(path, records);
        System.out.println();
        System.out.println(path);
        System.out.println(CsvWriter.header());
        for (BenchmarkRecord r : records) {
            System.out.println(CsvWriter.toLine(r));
        }
    }
}
