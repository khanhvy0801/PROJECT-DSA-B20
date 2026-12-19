package algorithms;

import model.Matrix;
import model.ProgressListener;
import model.Result;


public interface MatrixMultiplier {
    String name();
    Result multiply(Matrix a, Matrix b, long scratchBudgetBytes, ProgressListener listener);
}
