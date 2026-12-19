package test;

import algorithms.BlockedMultiplier;
import algorithms.NaiveMultiplier;
import memory.BlockSizeCalculator;
import memory.ScratchMemoryManager;
import memory.TrafficCounter;
import model.*;
import benchmark.BenchmarkRecord;
import benchmark.BenchmarkRunner;
import benchmark.CsvWriter;

public class TestSuite {
    private static int passed = 0, failed = 0;
    private static final NaiveMultiplier NAIVE = new NaiveMultiplier();

    public static void main(String[] args) {
        testDemoExample();
        testIncompatibleShapes();
        testIdentityAndZero();
        testTinyShapes();
        testFromArrayRejectsBadInput();
        testBlockSizeCalculator();
        testScratchMemoryManager();
        testTrafficFormulas();
        testBlockedDemoAndOddShapes();
        testBlockedRandomShapesAgainstNaive();
        testBlockedBudgetAndForcedBlock();
        testMedian();
        testMeasureNaive();
        testCsvLine();
        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    private static void check(String name, boolean ok) {
        System.out.println((ok ? "PASS  " : "FAIL  ") + name);
        if (ok) passed++; else failed++;
    }

    private static Matrix mul(Matrix a, Matrix b) {
        return NAIVE.multiply(a, b, 0, ProgressListener.NONE).c;
    }

    static void testDemoExample() {
        Matrix a = MatrixUtils.fromArray(new double[][]{{1, 2}, {3, 4}});
        Matrix b = MatrixUtils.fromArray(new double[][]{{5, 6}, {7, 8}});
        Matrix expected = MatrixUtils.fromArray(new double[][]{{19, 22}, {43, 50}});
        Matrix c = mul(a, b);
        check("demo 2x2", MatrixUtils.equalsWithTolerance(c, expected, 0));
        check("demo C[0][0] = 19", c.get(0, 0) == 19);
    }

    static void testIncompatibleShapes() {
        try {
            mul(new Matrix(2, 3), new Matrix(2, 2));
            check("incompatible shapes", false);
        } catch (MatrixShapeException e) {
            check("incompatible shapes", e.getMessage().contains("A is 2x3 but B is 2x2"));
        }
    }

    static void testIdentityAndZero() {
        Matrix a = MatrixUtils.randomInts(5, 5, -10, 10, 1);
        check("A x I = A", MatrixUtils.equalsWithTolerance(mul(a, MatrixUtils.identity(5)), a, 0));
        Matrix zero = new Matrix(5, 5);
        check("A x 0 = 0", MatrixUtils.equalsWithTolerance(mul(a, zero), zero, 0));
    }

    static void testTinyShapes() {
        Matrix one = mul(MatrixUtils.fromArray(new double[][]{{3}}),
                         MatrixUtils.fromArray(new double[][]{{4}}));
        check("1x1", one.get(0, 0) == 12);

        Matrix row = MatrixUtils.fromArray(new double[][]{{1, 2, 3}});
        Matrix col = MatrixUtils.fromArray(new double[][]{{4}, {5}, {6}});
        Matrix dot = mul(row, col);
        check("row x column = 1x1", dot.rows == 1 && dot.cols == 1 && dot.get(0, 0) == 32);

        Matrix outer = mul(col, row);   // 3x1 nhân 1x3 ra 3x3
        check("column x row = 3x3", outer.rows == 3 && outer.cols == 3 && outer.get(2, 1) == 12);
    }

    static void testFromArrayRejectsBadInput() {
        boolean nullRejected = false, raggedRejected = false;
        try { MatrixUtils.fromArray(null); } catch (IllegalArgumentException e) { nullRejected = true; }
        try { MatrixUtils.fromArray(new double[][]{{1, 2}, {3}}); }
        catch (IllegalArgumentException e) { raggedRejected = true; }
        check("fromArray rejects null", nullRejected);
        check("fromArray rejects ragged", raggedRejected);
    }
    //test của TV2 (phần của Hà Vy)
    static void testBlockSizeCalculator() {
        check("TV2 - 64 KB chooses block 52", BlockSizeCalculator.compute(65_536) == 52);
        check("TV2 - 10 bytes cannot fit one tile", BlockSizeCalculator.compute(10) == 0);
        check("TV2 - 24 bytes fits block 1", BlockSizeCalculator.compute(24) == 1);

        long budget = 8L * 1024 * 1024;
        int block = BlockSizeCalculator.compute(budget);
        check("TV2 - computed block respects budget and is maximal",
                BlockSizeCalculator.bytesNeeded(block) <= budget
                        && BlockSizeCalculator.bytesNeeded(block + 1) > budget);
    }

    static void testScratchMemoryManager() {
        ScratchMemoryManager manager = new ScratchMemoryManager(64);
        double[] first = manager.allocate(4);
        double[] second = manager.allocate(4);
        check("TV2 - manager tracks current and peak", manager.currentBytes() == 64
                && manager.peakBytes() == 64);

        manager.release(first);
        check("TV2 - manager tracks release", manager.currentBytes() == 32
                && manager.remainingBytes() == 32);
        manager.release(second);
        check("TV2 - manager returns to zero", manager.currentBytes() == 0
                && manager.peakBytes() == 64);

        boolean exceeded = false;
        try {
            manager.allocate(9);
        } catch (IllegalStateException expected) {
            exceeded = true;
        }
        check("TV2 - manager rejects budget overflow", exceeded);

        boolean doubleRelease = false;
        try {
            manager.release(first);
        } catch (IllegalArgumentException expected) {
            doubleRelease = true;
        }
        check("TV2 - manager rejects double release", doubleRelease);
    }

    static void testTrafficFormulas() {
        check("TV2 - naive traffic 4x4x4", TrafficCounter.naiveTraffic(4, 4, 4) == 144);
        check("TV2 - blocked traffic 4x4x4 b2", TrafficCounter.blockedTraffic(4, 4, 4, 2) == 80);

        TrafficCounter counter = new TrafficCounter();
        counter.add(7);
        counter.add(5);
        counter.reset();
        check("TV2 - traffic counter reset", counter.total() == 0);
    }

    static void testBlockedDemoAndOddShapes() {
        Matrix a = MatrixUtils.fromArray(new double[][]{{1, 2}, {3, 4}});
        Matrix b = MatrixUtils.fromArray(new double[][]{{5, 6}, {7, 8}});
        Matrix expected = MatrixUtils.fromArray(new double[][]{{19, 22}, {43, 50}});
        Result demo = new BlockedMultiplier(1).multiply(a, b, 24, ProgressListener.NONE);
        check("TV2 - blocked demo 2x2 exact", MatrixUtils.equalsWithTolerance(demo.c, expected, 0));
        check("TV2 - blocked demo scratch is 24 bytes", demo.scratchPeakBytes == 24);

        int[][] sizes = {{37, 41, 29}, {41, 37, 53}, {100, 100, 100}, {3, 17, 2}};
        boolean allCorrect = true;
        for (int[] size : sizes) {
            Matrix x = MatrixUtils.randomInts(size[0], size[1], -10, 10, 11);
            Matrix y = MatrixUtils.randomInts(size[1], size[2], -10, 10, 12);
            Matrix reference = NAIVE.multiply(x, y, 0, ProgressListener.NONE).c;
            Result result = new BlockedMultiplier(16).multiply(x, y,
                    3L * 16 * 16 * Matrix.BYTES_PER_ELEMENT, ProgressListener.NONE);
            allCorrect &= MatrixUtils.equalsWithTolerance(reference, result.c, 0);
        }
        check("TV2 - edge tiles and rectangular matrices", allCorrect);
    }

    static void testBlockedRandomShapesAgainstNaive() {
        boolean allCorrect = true;
        boolean allTrafficExact = true;
        for (int seed = 0; seed < 20; seed++) {
            int m = 1 + (seed * 7 % 23);
            int n = 1 + (seed * 11 % 19);
            int p = 1 + (seed * 13 % 17);
            int block = 1 + (seed % 8);
            Matrix a = MatrixUtils.randomInts(m, n, -10, 10, seed + 100);
            Matrix b = MatrixUtils.randomInts(n, p, -10, 10, seed + 200);
            Matrix reference = NAIVE.multiply(a, b, 0, ProgressListener.NONE).c;
            Result result = new BlockedMultiplier(block).multiply(a, b,
                    BlockSizeCalculator.bytesNeeded(block), ProgressListener.NONE);
            allCorrect &= MatrixUtils.equalsWithTolerance(reference, result.c, 0);
            allTrafficExact &= result.trafficElements == TrafficCounter.blockedTraffic(m, n, p, block);
        }
        check("TV2 - 20 deterministic random shapes match Naive", allCorrect);
        check("TV2 - actual traffic matches theoretical formula", allTrafficExact);
    }

    static void testBlockedBudgetAndForcedBlock() {
        Matrix a = new Matrix(4, 4);
        Matrix b = new Matrix(4, 4);

        boolean tooSmallRejected = false;
        try {
            new BlockedMultiplier().multiply(a, b, 23, ProgressListener.NONE);
        } catch (IllegalArgumentException expected) {
            tooSmallRejected = expected.getMessage().contains("24 bytes");
        }
        check("TV2 - budget below 24 bytes rejected clearly", tooSmallRejected);

        boolean forcedBlockRejected = false;
        try {
            new BlockedMultiplier(2).multiply(a, b, 95, ProgressListener.NONE);
        } catch (IllegalStateException expected) {
            forcedBlockRejected = expected.getMessage().contains("budget exceeded");
        }
        check("TV2 - forced block still obeys budget", forcedBlockRejected);

        Result clamped = new BlockedMultiplier().multiply(a, b, 1_000_000, ProgressListener.NONE);
        check("TV2 - block size clamped to matrix dimensions", clamped.blockSize == 4);
        check("TV2 - scratch peak never exceeds budget", clamped.scratchPeakBytes <= 1_000_000);
    }

    // test của Nhật Ánh, phần benchmark

    static void testMedian() {
        check("median odd length", BenchmarkRunner.median(new double[]{5, 7, 6, 90, 6}) == 6);
        check("median even length", BenchmarkRunner.median(new double[]{4, 1, 3, 2}) == 2.5);
    }

    static void testMeasureNaive() {
        Matrix a = MatrixUtils.randomInts(8, 6, -10, 10, 1);
        Matrix b = MatrixUtils.randomInts(6, 5, -10, 10, 2);
        BenchmarkRecord r = new BenchmarkRunner(1, 3).measure(NAIVE, a, b, 0, null);
        check("benchmark result is correct", r.correct);
        check("benchmark shape", r.m == 8 && r.n == 6 && r.p == 5);
        check("benchmark traffic", r.trafficElements == 2 * 8 * 6 * 5 + 8 * 5);

        Matrix wrong = new Matrix(8, 5);
        BenchmarkRecord bad = new BenchmarkRunner(0, 1).measure(NAIVE, a, b, 0, wrong);
        check("benchmark detects wrong result", !bad.correct);
    }

    static void testCsvLine() {
        BenchmarkRecord r = new BenchmarkRecord();
        r.method = "Naive i-j-k";
        r.medianMillis = 1.5;
        check("csv uses a dot for decimals", CsvWriter.toLine(r).contains(",1.500000,"));
        check("csv column count",
                CsvWriter.toLine(r).split(",").length == CsvWriter.header().split(",").length);
    }
}
