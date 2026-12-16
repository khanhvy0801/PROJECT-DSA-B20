package benchmark;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.List;
import java.util.Locale;

public class CsvWriter {

    public static String header() {
        return "method,m,n,p,budgetBytes,blockSize,medianMillis,scratchPeakBytes,trafficElements,correct";
    }

    public static String toLine(BenchmarkRecord r) {
        // Locale.ROOT so the decimal separator is always a dot
        return String.format(Locale.ROOT, "%s,%d,%d,%d,%d,%d,%.6f,%d,%d,%b",
                r.method, r.m, r.n, r.p, r.budgetBytes, r.blockSize,
                r.medianMillis, r.scratchPeakBytes, r.trafficElements, r.correct);
    }

    public static void write(String path, List<BenchmarkRecord> records) throws IOException {
        File file = new File(path);
        File folder = file.getParentFile();
        if (folder != null && !folder.exists() && !folder.mkdirs())
            throw new IOException("Cannot create folder " + folder);

        try (PrintWriter out = new PrintWriter(file, "UTF-8")) {
            out.println(header());
            for (BenchmarkRecord r : records) {
                out.println(toLine(r));
            }
        }
    }
}
