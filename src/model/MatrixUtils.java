package model;

import java.util.Random;

public final class MatrixUtils {
    private MatrixUtils() { }

    public static Matrix fromArray(double[][] arr) {
        if (arr == null || arr.length == 0 || arr[0] == null || arr[0].length == 0)
            throw new IllegalArgumentException("Array must not be null or empty");
        int rows = arr.length, cols = arr[0].length;
        Matrix m = new Matrix(rows, cols);
        for (int i = 0; i < rows; i++) {
            if (arr[i] == null || arr[i].length != cols)
                throw new IllegalArgumentException(
                    "Ragged array: row " + i + "does not have " + cols + " columns");
            System.arraycopy(arr[i], 0, m.data, i * cols, cols);
        }
        return m;
    }

    public static double[][] toArray(Matrix m) {
        double[][] arr = new double[m.rows][m.cols];
        for (int i = 0; i < m.rows; i++) 
            System.arraycopy(m.data, i * m.cols, arr[i], 0, m.cols);
        return arr;
    }

    public static Matrix identity(int n) {
        Matrix m = new Matrix(n, n);
        for (int i = 0; i < n; i++)
            m.data[i * n + i] = 1;
        return m;
    }

    //integer in [min, max]; same seed -> same matrix
    public static Matrix randomInts(int rows, int cols, int min, int max, long seed) {
        if (min > max) throw new IllegalArgumentException("min > max");
        Random rnd = new Random(seed);
        Matrix m = new Matrix(rows, cols);
        for (int i = 0; i < m.data.length; i++)
            m.data[i] = min + rnd.nextInt(max - min + 1);
        return m;
    }

    public static boolean equalsWithTolerance(Matrix x, Matrix y, double tol) {
        if (x.rows != y.rows || x.cols != y.cols) return false;
        for (int i = 0; i < x.data.length; i++)
            if (Math.abs(x.data[i] - y.data[i]) > tol) return false;
        return true;
    }

    public static double checksum(Matrix m) {
        double sum = 0;
        for (double v : m.data) sum += v;
        return sum;
    }

    public static void requireCompatible(Matrix a, Matrix b) {
        if (a.cols != b.rows)
            throw new MatrixShapeException("Cannot multiply: A is " + a.rows + "x" + a.cols
                + " but B is " + b.rows + "x" + b.cols
                + " (A has " + a.cols + " columns, B has " + b.rows + " rows).");
    }
}
