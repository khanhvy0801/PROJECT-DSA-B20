package model;

public final class Matrix {
    public static final int BYTES_PER_ELEMENT = 8;
    public final int rows, cols;
    public final double[] data;

    public Matrix(int rows, int cols) {
        if (rows <= 0 || cols <= 0)
            throw new IllegalArgumentException("rows and cols must be positive");
        this.rows = rows;
        this.cols = cols;
        this.data = new double[Math.multiplyExact(rows, cols)];
    }

    public double get(int i, int j) {
        check(i, j);
        return data[i * cols + j];
    }

    public void set(int i, int j, double v) {
        check(i, j);
        data[i * cols + j] = v;
    }

    public long sizeBytes() {
        return (long) rows * cols * BYTES_PER_ELEMENT;
    }

    public Matrix copy() {
        Matrix m = new Matrix(rows, cols);
        System.arraycopy(data, 0, m.data, 0, data.length);
        return m;
    }

    private void check(int i, int j) {
        if (i < 0 || i >= rows || j < 0 || j >= cols)
            throw new IndexOutOfBoundsException("(" + i + "," + j + ") is outside " + rows + "x" + cols);
    }
}