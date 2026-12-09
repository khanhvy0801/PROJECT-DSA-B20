package test;

import algorithms.NaiveMultiplier;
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
}
