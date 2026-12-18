package test;

import algorithms.NaiveMultiplier;
import algorithms.BlockedMultiplier;
import benchmark.BenchmarkRecord;
import benchmark.BenchmarkRunner;
import benchmark.CsvWriter;
import memory.BlockSizeCalculator;
import memory.ScratchMemoryManager;
import memory.TrafficCounter;
import model.*;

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
        testTrafficCounter();
        testBlockedAgainstNaive();
        testBlockedEdgeTilesAndProgress();
        testBlockedRejectsSmallBudget();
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

    static void testBlockSizeCalculator() {
        check("block size 65536 bytes = 52", BlockSizeCalculator.compute(65536) == 52);
        check("block size below minimum = 0", BlockSizeCalculator.compute(23) == 0);
        check("block size exact minimum = 1", BlockSizeCalculator.compute(24) == 1);
        int b = BlockSizeCalculator.compute(65536);
        check("block size fits budget", BlockSizeCalculator.bytesNeeded(b) <= 65536);
        check("next block does not fit", BlockSizeCalculator.bytesNeeded(b + 1) > 65536);
    }

    static void testScratchMemoryManager() {
        ScratchMemoryManager manager = new ScratchMemoryManager(1000);
        double[] first = manager.allocate(50);
        check("scratch current after allocate", manager.currentBytes() == 400);
        check("scratch remaining after allocate", manager.remainingBytes() == 600);
        double[] second = manager.allocate(25);
        check("scratch peak tracks maximum", manager.peakBytes() == 600);
        manager.release(first);
        check("scratch current after release", manager.currentBytes() == 200);
        manager.release(second);
        check("scratch fully released", manager.currentBytes() == 0 && manager.remainingBytes() == 1000);
        check("scratch peak is retained", manager.peakBytes() == 600);
        boolean exceeded = false;
        try { manager.allocate(126); } catch (IllegalStateException e) { exceeded = true; }
        check("scratch budget enforced", exceeded);
    }

    static void testTrafficCounter() {
        check("naive traffic 4x4x4 = 144", TrafficCounter.naiveTraffic(4, 4, 4) == 144);
        check("blocked traffic 4x4x4 b=2 = 80", TrafficCounter.blockedTraffic(4, 4, 4, 2) == 80);
        TrafficCounter counter = new TrafficCounter();
        counter.add(10); counter.add(5);
        check("traffic add and total", counter.total() == 15);
        counter.reset();
        check("traffic reset", counter.total() == 0);
    }

    static void testBlockedAgainstNaive() {
        NaiveMultiplier naive = new NaiveMultiplier();
        BlockedMultiplier blocked = new BlockedMultiplier();
        int[][] shapes = {{1,1,1}, {2,3,4}, {4,4,4}, {7,5,9}, {37,41,19}, {100,73,61}};
        boolean allCorrect = true;
        for (int i = 0; i < shapes.length; i++) {
            int m = shapes[i][0], n = shapes[i][1], p = shapes[i][2];
            Matrix a = MatrixUtils.randomInts(m, n, -5, 5, 100 + i);
            Matrix b = MatrixUtils.randomInts(n, p, -5, 5, 200 + i);
            Matrix expected = naive.multiply(a, b, 0, ProgressListener.NONE).c;
            Result actual = blocked.multiply(a, b, 24L * 4 * 4, ProgressListener.NONE);
            allCorrect &= MatrixUtils.equalsWithTolerance(expected, actual.c, 0);
            allCorrect &= actual.scratchPeakBytes <= 24L * 4 * 4;
            allCorrect &= actual.trafficElements == TrafficCounter.blockedTraffic(m, n, p, actual.blockSize);
        }
        check("blocked equals naive across rectangular and edge shapes", allCorrect);
    }

    static void testBlockedEdgeTilesAndProgress() {
        Matrix a = MatrixUtils.randomInts(5, 7, -3, 3, 11);
        Matrix b = MatrixUtils.randomInts(7, 6, -3, 3, 12);
        Matrix expected = NAIVE.multiply(a, b, 0, ProgressListener.NONE).c;
        final int[] callbacks = {0};
        Result result = new BlockedMultiplier(2).multiply(a, b, 24L * 4, (r0, r1, c0, c1) -> {
            callbacks[0]++;
            if (r0 < 0 || r1 > 5 || c0 < 0 || c1 > 6 || r0 >= r1 || c0 >= c1)
                throw new AssertionError("Invalid progress region");
        });
        check("forced block size respects budget", result.blockSize == 2 && result.scratchPeakBytes == 96);
        check("edge tiles produce correct result", MatrixUtils.equalsWithTolerance(expected, result.c, 0));
        check("progress callback once per output tile", callbacks[0] == 9);
        check("blocked traffic matches formula", result.trafficElements == TrafficCounter.blockedTraffic(5, 7, 6, 2));
    }

    static void testBlockedRejectsSmallBudget() {
        boolean rejected = false;
        try {
            new BlockedMultiplier().multiply(new Matrix(1, 1), new Matrix(1, 1), 23, ProgressListener.NONE);
        } catch (IllegalArgumentException e) { rejected = e.getMessage().contains("24 bytes"); }
        check("blocked rejects budget below 24 bytes", rejected);
    }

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
