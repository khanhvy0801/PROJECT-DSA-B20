package UI;

import algorithms.*;
import benchmark.*;
import memory.BlockSizeCalculator;
import model.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.*;
import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Matrix Compute Lab GUI (run: java gui.MatrixComputeLab). All numbers come from the multipliers' Result objects;
 *  the animation only REPLAYS recorded regions after the run, so it never affects the measured time. */
public class MatrixComputeLab extends JFrame {
    private static final int SMALL = 12;                    // up to 12x12 is shown/edited as a grid
    private static final Color TEAL = new Color(0x1B7F79), ORANGE = new Color(0xF5A623), DONE_BG = new Color(0xBFE6DF), CUR_BG = new Color(0xFFD27F);
    private static final Color GOOD = new Color(0x1B7F3A), BAD = new Color(0xC0392B), GRAY = Color.DARK_GRAY;
    private static final Color[] PALETTE = {new Color(0x2E86AB), new Color(0xF18F01), new Color(0x1B998B)};
    // Add more strategies here and they appear in the GUI automatically.
    private final List<MatrixMultiplier> methods = Arrays.<MatrixMultiplier>asList(new NaiveMultiplier(), new BlockedMultiplier());
    private final MatrixMultiplier reference = new NaiveMultiplier();
    // ---- inputs ----
    private final JSpinner aRows = spin(2, 1, 2048, 1), aCols = spin(2, 1, 2048, 1), bRows = spin(2, 1, 2048, 1), bCols = spin(2, 1, 2048, 1);
    private final JSpinner scratchKb = spin(2048, 0, 262144, 256), blockSize = spin(0, 0, 2048, 1);
    private final JSpinner warmups = spin(1, 0, 20, 1), timedRuns = spin(5, 1, 51, 2), seed = spin(42, 0, 999999, 1);
    private final JComboBox<String> methodBox = new JComboBox<String>();
    private final JComboBox<String> speedBox = new JComboBox<String>(new String[]{"Instant", "Fast (~1 s)", "Normal (~3 s)", "Slow (~8 s)"});
    private final String[] presetNames = {"Spec example 2x2", "Invalid shape 2x3 * 2x2", "Random 128x128", "Random 256x256", "Random 512x512",
            "E2: 512x64 * 64x512", "E2: 64x512 * 512x64", "E2: 512x512 * 512x1"};
    private final int[][] presetDims = {{2, 2, 2, 2}, {2, 3, 2, 2}, {128, 128, 128, 128}, {256, 256, 256, 256}, {512, 512, 512, 512},
            {512, 64, 64, 512}, {64, 512, 512, 64}, {512, 512, 512, 1}};
    private final JComboBox<String> presetBox = new JComboBox<String>(presetNames);
    private final JLabel statusLabel = new JLabel(), blockHint = new JLabel();
    private final JButton runBtn = new JButton("RUN"), exportBtn = new JButton("Export results to CSV...");
    private final List<BenchmarkRecord> records = new ArrayList<BenchmarkRecord>();   // every measured run, for CsvWriter

    // ---- workspace + results ----
    private final DefaultTableModel aModel = new DefaultTableModel(), bModel = new DefaultTableModel();
    private final CModel cModel = new CModel();
    private final MatrixView aView = new MatrixView("A", aModel), bView = new MatrixView("B", bModel), cView = new MatrixView("C = A x B", cModel);
    private final ProgressCanvas canvas = new ProgressCanvas();
    private final Card cardOk = new Card("CORRECTNESS"), cardTime = new Card("TIME"), cardScratch = new Card("SCRATCH PEAK / BUDGET"), cardTraffic = new Card("TRAFFIC (ESTIMATE)");
    private final DefaultTableModel resultsModel = new DefaultTableModel(new String[]{"#", "A x B", "Method", "Budget", "Block",
            "Median (ms)", "Scratch", "Traffic (est.)", "Max |error|", "Correct"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTextArea memoryArea = new JTextArea();
    private final BarChart timeChart = new BarChart("Runtime (ms)"), trafficChart = new BarChart("Traffic (est. element accesses)"), scratchChart = new BarChart("Scratch peak (KB)");
    private int runCounter = 0;

    // ---- replay state (EDT only) ----
    private Matrix resultC;
    private List<int[]> trace;
    private int shown, batchStart;
    private String replayName = "", rejectNote = "";   // rejectNote: why a method was skipped (kept in the status line)
    private javax.swing.Timer replayTimer;
    private Runnable pendingCards;                       // fills the result cards once the run + replay are finished

    public MatrixComputeLab() {
        super("Matrix Compute Lab - Matrix Computing under Memory Limits");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        for (MatrixMultiplier m : methods) methodBox.addItem(m.name());
        methodBox.addItem("Compare all methods");
        methodBox.setSelectedIndex(methods.size());
        speedBox.setSelectedIndex(1);
        JLabel title = new JLabel("  MATRIX COMPUTE LAB");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 20f));
        title.setBorder(new EmptyBorder(8, 4, 8, 4));
        JPanel cards = new JPanel(new GridLayout(1, 4, 8, 0)), south = new JPanel(new BorderLayout(0, 4));
        for (Card c : allCards()) cards.add(c);
        south.add(statusLabel, BorderLayout.NORTH);
        south.add(cards);
        JPanel root = new JPanel(new BorderLayout(8, 8));
        root.add(title, BorderLayout.NORTH);
        root.add(buildInputs(), BorderLayout.WEST);
        root.add(buildCenter(), BorderLayout.CENTER);
        root.add(south, BorderLayout.SOUTH);
        setContentPane(root);
        for (JSpinner s : new JSpinner[]{aRows, aCols, bRows, bCols}) s.addChangeListener(e -> onDimsChanged());
        runBtn.addActionListener(e -> onRun());
        exportBtn.addActionListener(e -> onExport());
        scratchKb.addChangeListener(e -> updateHint());
        blockSize.addChangeListener(e -> updateHint());
        updateHint();
        applyPreset(0);
        presetBox.addActionListener(e -> applyPreset(presetBox.getSelectedIndex()));
        setSize(1250, 820);
        setLocationRelativeTo(null);
    }

    // ================================= layout =================================
    private JPanel buildInputs() {
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBorder(new EmptyBorder(0, 8, 0, 0));
        p.add(form("Shapes (A is m x n, B is n x p)", new String[]{"A rows (m)", "A cols (n)", "B rows (n)", "B cols (p)"},
                new JComponent[]{aRows, aCols, bRows, bCols}));
        p.add(form("Data", new String[]{"Preset", "Random seed"}, new JComponent[]{presetBox, seed}));
        p.add(form("Experiment", new String[]{"Scratch budget (KB)", "Block size (0 = auto)", "", "Method", "Warm-up runs", "Timed runs (median)", "Replay speed"},
                new JComponent[]{scratchKb, blockSize, blockHint, methodBox, warmups, timedRuns, speedBox}));
        runBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        exportBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        p.add(runBtn);
        p.add(exportBtn);
        p.add(Box.createVerticalGlue());
        p.setPreferredSize(new Dimension(320, 100));
        return p;
    }

    private JComponent buildCenter() {
        JPanel row = new JPanel(new GridBagLayout());
        GridBagConstraints g = new GridBagConstraints();
        g.fill = GridBagConstraints.BOTH;
        g.weighty = 1;
        g.insets = new Insets(4, 4, 4, 4);
        Component[] parts = {aView, new JLabel(" x "), bView, new JLabel(" = "), cView};
        for (int i = 0; i < parts.length; i++) { g.gridx = i; g.weightx = i % 2 == 0 ? 1 : 0; row.add(parts[i], g); }
        JPanel map = new JPanel(new BorderLayout());
        map.setBorder(BorderFactory.createTitledBorder("Progress map of C  (orange = being computed, teal = finished)"));
        map.add(canvas);
        JSplitPane workspace = new JSplitPane(JSplitPane.VERTICAL_SPLIT, row, map);
        workspace.setResizeWeight(0.5);

        memoryArea.setEditable(false);
        memoryArea.setLineWrap(true);
        memoryArea.setWrapStyleWord(true);
        JSplitPane results = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JScrollPane(new JTable(resultsModel)), new JScrollPane(memoryArea));
        results.setResizeWeight(0.4);

        JPanel charts = new JPanel(new GridLayout(1, 3, 8, 0));
        for (BarChart c : new BarChart[]{timeChart, trafficChart, scratchChart}) charts.add(c);
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Live workspace", workspace);
        tabs.addTab("Results & memory (all runs)", results);
        tabs.addTab("Charts (latest run)", charts);
        return tabs;
    }

    // ================================= actions =================================
    private void onDimsChanged() {
        clearResult();
        updateHint();
        int[] d = {iv(aRows), iv(aCols), iv(bRows), iv(bCols)};
        aView.show(aModel, d[0], d[1], "A (" + d[0] + "x" + d[1] + ")");
        bView.show(bModel, d[2], d[3], "B (" + d[2] + "x" + d[3] + ")");
    }
    private void applyPreset(int idx) {
        int[] d = presetDims[idx];
        aRows.setValue(d[0]); aCols.setValue(d[1]); bRows.setValue(d[2]); bCols.setValue(d[3]);
        onDimsChanged();
        if (idx == 0) {
            scratchKb.setValue(2048);
            blockSize.setValue(0);
            fill(aModel, new double[][]{{1, 2}, {3, 4}});
            fill(bModel, new double[][]{{5, 6}, {7, 8}});
        } else if (idx == 1) {
            fill(aModel, new double[][]{{1, 2, 3}, {4, 5, 6}});
            fill(bModel, new double[][]{{1, 2}, {3, 4}});
        }
        setStatus("Preset loaded: " + presetNames[idx] + ". Edit small matrices if you like, then press RUN.", null);
    }
    private void onRun() {
        stopReplay();
        final Matrix a, b;
        try {
            a = readMatrix(aModel, iv(aRows), iv(aCols), 0);
            b = readMatrix(bModel, iv(bRows), iv(bCols), 1);
            MatrixUtils.requireCompatible(a, b);
        } catch (MatrixShapeException ex) {
            showRejected(ex.getMessage());
            return;
        } catch (IllegalArgumentException ex) {
            setStatus("Input error: " + ex.getMessage(), BAD);
            return;
        }
        final long budget = iv(scratchKb) * 1024L;
        final int warm = iv(warmups), reps = iv(timedRuns), sel = methodBox.getSelectedIndex();
        final int[] shape = {a.rows, a.cols, b.rows, b.cols};
        final List<MatrixMultiplier> selected = new ArrayList<MatrixMultiplier>();
        for (int i = 0; i < methods.size(); i++)
            if (sel >= methods.size() || sel == i)
                selected.add(methods.get(i) instanceof BlockedMultiplier ? new BlockedMultiplier(iv(blockSize)) : methods.get(i));
        runBtn.setEnabled(false);
        pendingCards = null;
        for (Card c : allCards()) c.set("running...", GRAY);
        setStatus("Running " + selected.size() + " method(s): " + warm + " warm-up + " + reps + " timed run(s) each ...", null);

        new SwingWorker<List<Run>, Void>() {
            @Override protected List<Run> doInBackground() {
                Matrix ref = reference.multiply(a, b, 0, ProgressListener.NONE).c;   // trusted reference
                BenchmarkRunner runner = new BenchmarkRunner(warm, reps);            // same timing method as the CSV benchmarks
                List<Run> runs = new ArrayList<Run>();
                for (MatrixMultiplier mm : selected) {
                    try {
                        BenchmarkRecord rec = runner.measure(mm, a, b, budget, ref); // warm-ups, median of timed runs, exact check
                        final List<int[]> tr = new ArrayList<int[]>();
                        Matrix c = mm.multiply(a, b, budget, (r0, r1, c0, c1) -> tr.add(new int[]{r0, r1, c0, c1})).c;   // untimed run: C + regions for the replay
                        runs.add(new Run(mm.name(), rec, c, tr, maxDiff(c, ref), null));
                    } catch (IllegalArgumentException | IllegalStateException ex) {  // budget < 24 B (IAE) or tile does not fit the budget (ISE)
                        runs.add(new Run(mm.name(), null, null, null, 0, ex instanceof IllegalStateException
                                ? "block size too large for this budget (" + ex.getMessage() + ")" : ex.getMessage()));
                    }
                }
                return runs;
            }

            @Override protected void done() {
                runBtn.setEnabled(true);
                try {
                    List<Run> runs = get();
                    if (iv(aRows) != shape[0] || iv(aCols) != shape[1] || iv(bRows) != shape[2] || iv(bCols) != shape[3])
                        setStatus("Shapes changed during the run - result discarded. Press RUN again.", BAD);
                    else showRuns(a, b, budget, runs);
                } catch (Exception ex) {
                    Throwable t = ex.getCause() != null ? ex.getCause() : ex;
                    if (t instanceof MatrixShapeException) showRejected(t.getMessage());
                    else setStatus(t instanceof OutOfMemoryError ? "Out of memory: use smaller matrices or a larger -Xmx." : "Run failed: " + t, BAD);
                }
            }
        }.execute();
    }
    private void showRejected(String message) {
        clearResult();
        cardOk.set("REJECTED", BAD);
        setStatus("SHAPE ERROR: " + message, BAD);
    }
    private void showRuns(Matrix a, Matrix b, long budget, List<Run> runs) {
        List<Run> ok = new ArrayList<Run>();
        StringBuilder skipped = new StringBuilder();
        String shape = a.rows + "x" + a.cols + " * " + b.rows + "x" + b.cols;
        for (Run r : runs) {
            if (r.error == null) { ok.add(r); continue; }
            skipped.append("  ").append(r.name).append(" REJECTED: ").append(r.error);
            resultsModel.addRow(new Object[]{++runCounter, shape, r.name, human(budget), "-", "-", "-", "-", "-", "REJECTED"});
        }
        if (ok.isEmpty()) {
            clearResult();
            cardOk.set("REJECTED", BAD);
            setStatus(skipped.toString().trim(), BAD);
            return;
        }
        Run focus = ok.get(0);                           // replay the method with the finest-grained regions
        boolean allOk = true;
        for (Run r : ok) { if (r.trace.size() > focus.trace.size()) focus = r; allOk &= r.rec.correct; }
        resultC = focus.c;
        trace = focus.trace;
        replayName = focus.name;
        shown = batchStart = 0;
        final Run shownRun = focus;
        final boolean allPass = allOk;
        pendingCards = () -> {                           // shown only when the replay has finished
            cardOk.set(allPass ? "PASS" : "FAIL", allPass ? GOOD : BAD);
            cardTime.set(fmtTime(shownRun.rec.medianMillis) + " (" + shownRun.name + ", median)", GRAY);
            cardScratch.set(human(shownRun.rec.scratchPeakBytes) + " / " + human(budget), GRAY);
            cardTraffic.set(compact(shownRun.rec.trafficElements), GRAY);
        };
        for (Card c : allCards()) c.set("replaying...", GRAY);

        int n = ok.size();
        String[] names = new String[n];
        double[] time = new double[n], traffic = new double[n], scratch = new double[n];
        for (int i = 0; i < n; i++) {
            Run r = ok.get(i);
            BenchmarkRecord rec = r.rec;
            records.add(rec);
            names[i] = r.name;
            time[i] = rec.medianMillis;
            traffic[i] = rec.trafficElements;
            scratch[i] = rec.scratchPeakBytes / 1024.0;
            resultsModel.addRow(new Object[]{++runCounter, shape, r.name, human(budget), rec.blockSize == 0 ? "-" : rec.blockSize,
                    sig(rec.medianMillis), human(rec.scratchPeakBytes), compact(rec.trafficElements),
                    fmt(r.maxErr), rec.correct ? "PASS" : "FAIL"});
        }
        timeChart.set(names, time);
        trafficChart.set(names, traffic);
        scratchChart.set(names, scratch);

        long cBytes = (long) a.rows * b.cols * Matrix.BYTES_PER_ELEMENT;
        StringBuilder sb = new StringBuilder("STORAGE (dense row-major double[], 8 bytes per element)\n  A = " + human(a.sizeBytes()) + ", B = "
                + human(b.sizeBytes()) + ", C = " + human(cBytes) + ", total = " + human(a.sizeBytes() + b.sizeBytes() + cBytes)
                + "\n\nSCRATCH MEMORY (temporary tiles, counted separately from the storage above)\n  declared budget = " + human(budget) + "\n");
        for (Run r : runs)
            sb.append("  " + r.name + (r.error != null ? ": REJECTED - " + r.error + "\n" : ": peak " + human(r.rec.scratchPeakBytes)
                                                                                            + (r.rec.scratchPeakBytes <= budget ? " (within budget)\n" : " (OVER budget)\n")));
        sb.append("\nChecksum of C = " + fmt(MatrixUtils.checksum(resultC)) + "\nEnvironment: " + EnvironmentInfo.describe()
                + "\n\nNOTES: Time is the median of the timed runs after the warm-ups, measured inside each algorithm (same as the CSV benchmarks). "
                + "Traffic is the project's analytical model, not a hardware counter. Correct = bit-exact match with the naive reference. "
                + "The animation replays one extra untimed run and does not affect timing.");
        memoryArea.setText(sb.toString());
        memoryArea.setCaretPosition(0);
        cModel.fireTableStructureChanged();
        cView.show(cModel, resultC.rows, resultC.cols, "C = A x B (" + resultC.rows + "x" + resultC.cols + ")");
        rejectNote = skipped.toString();
        setStatus("Measured. Replaying " + replayName + " ..." + rejectNote, rejectNote.isEmpty() ? null : BAD);
        startReplay();
    }
    private void updateHint() {
        long budget = iv(scratchKb) * 1024L;
        int b = iv(blockSize) > 0 ? iv(blockSize) : BlockSizeCalculator.compute(budget);
        if (b > 0) b = Math.min(b, Math.max(iv(aRows), Math.max(iv(aCols), iv(bCols))));   // the multiplier never uses a tile larger than the matrices
        long need = b == 0 ? 0 : BlockSizeCalculator.bytesNeeded(b);
        boolean bad = b == 0 || need > budget;
        blockHint.setText(b == 0 ? "Blocked rejects: budget < 24 B" : "tile " + b + "x" + b + " = " + human(need) + (bad ? " > budget" : ""));
        blockHint.setForeground(bad ? BAD : GRAY);
    }
    private void onExport() {
        if (records.isEmpty()) { setStatus("Nothing to export yet - press RUN first.", BAD); return; }
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new File("results/gui_results.csv"));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        try {
            CsvWriter.write(fc.getSelectedFile().getPath(), records);
            setStatus("Saved " + records.size() + " rows to " + fc.getSelectedFile().getPath(), null);
        } catch (IOException ex) { setStatus("Cannot write CSV: " + ex.getMessage(), BAD); }
    }

    // ================================= replay =================================
    private void startReplay() {
        stopReplay();
        double secs = new double[]{0, 1, 3, 8}[speedBox.getSelectedIndex()];
        final int total = trace.size();
        if (total == 0 || secs <= 0) { finishReplay(); return; }
        final int delay = (int) Math.max(30, Math.min(1000, secs * 1000.0 / total));
        final int step = Math.max(1, (int) Math.ceil(total * delay / (secs * 1000.0)));
        replayTimer = new javax.swing.Timer(delay, e -> {
            if (shown >= total) finishReplay();
            else { batchStart = shown; shown = Math.min(total, shown + step); refresh(); }
        });
        replayTimer.start();
    }

    private void finishReplay() {
        stopReplay();
        shown = batchStart = trace.size();
        refresh();
        if (pendingCards != null) { pendingCards.run(); pendingCards = null; }
        setStatus("Finished. C computed (" + replayName + " shown)." + rejectNote, rejectNote.isEmpty() ? null : BAD);
    }

    private void stopReplay() { if (replayTimer != null) { replayTimer.stop(); replayTimer = null; } }
    private void refresh() { cModel.fireTableDataChanged(); canvas.repaint(); }
    private Card[] allCards() { return new Card[]{cardOk, cardTime, cardScratch, cardTraffic}; }
    private void clearResult() {
        stopReplay();
        pendingCards = null;
        for (Card c : allCards()) c.set("-", GRAY);          // never leave an old result on screen
        rejectNote = "";
        resultC = null;
        trace = null;
        shown = batchStart = 0;
        cModel.fireTableStructureChanged();
        cView.show(cModel, 0, 0, "C = A x B (appears after RUN)");
        canvas.repaint();
    }

    /** 0 = not computed yet, 1 = finished, 2 = in the region being computed right now. */
    private int cellState(int r, int c) {
        int st = 0;
        for (int e = 0; trace != null && e < shown && e < trace.size(); e++) {
            int[] t = trace.get(e);
            if (r >= t[0] && r < t[1] && c >= t[2] && c < t[3]) st = e >= batchStart ? 2 : 1;
        }
        return st;
    }

    // ================================= helpers =================================
    /** Small matrices come from the editable grid; large ones are seeded random integers in [-9, 9]. */
    private Matrix readMatrix(DefaultTableModel mdl, int r, int c, int seedOffset) {
        if (r > SMALL || c > SMALL) return MatrixUtils.randomInts(r, c, -9, 9, iv(seed) + seedOffset);
        (seedOffset == 0 ? aView : bView).stopEditing();
        Matrix m = new Matrix(r, c);
        for (int i = 0; i < r; i++)
            for (int j = 0; j < c; j++) {
                String s = String.valueOf(mdl.getValueAt(i, j)).trim();
                double v;
                try { v = Double.parseDouble(s); } catch (NumberFormatException ex) { v = Double.NaN; }
                if (Double.isNaN(v) || Double.isInfinite(v))
                    throw new IllegalArgumentException("cell (" + i + "," + j + ") of " + (seedOffset == 0 ? "A" : "B") + " is not a finite number: \"" + s + "\"");
                m.data[i * c + j] = v;
            }
        return m;
    }
    private static void fill(DefaultTableModel mdl, double[][] vals) {
        for (int i = 0; i < vals.length; i++)
            for (int j = 0; j < vals[i].length; j++) mdl.setValueAt(fmt(vals[i][j]), i, j);
    }
    private static double maxDiff(Matrix x, Matrix y) {
        double mx = 0;
        for (int i = 0; i < x.data.length; i++) mx = Math.max(mx, Math.abs(x.data[i] - y.data[i]));
        return mx;
    }
    private void setStatus(String text, Color color) { statusLabel.setText(text); statusLabel.setForeground(color == null ? GRAY : color); }
    private static int iv(JSpinner s) { return ((Number) s.getValue()).intValue(); }
    private static JSpinner spin(int v, int min, int max, int step) {
        JSpinner s = new JSpinner(new SpinnerNumberModel(v, min, max, step));
        ((JSpinner.DefaultEditor) s.getEditor()).getTextField().setColumns(7);
        return s;
    }
    private static String fmt(double v) { return v == Math.rint(v) && Math.abs(v) < 1e15 ? Long.toString((long) v) : String.format(Locale.ROOT, "%.4g", v); }
    private static String ms(long nanos) { return String.format(Locale.ROOT, "%.3f ms", nanos / 1e6); }
    private static String human(long b) {
        if (b < 1024) return b + " B";
        return b < 1048576 ? String.format(Locale.ROOT, "%.2f KB", b / 1024.0) : String.format(Locale.ROOT, "%.2f MB", b / 1048576.0);
    }
    private static String compact(double v) {
        if (v >= 1e6) return String.format(Locale.ROOT, "%.2f M", v / 1e6);
        if (v >= 1e4) return String.format(Locale.ROOT, "%.1f K", v / 1e3);
        return sig(v);
    }
    /** 3 significant digits without exponent or trailing zeros: 0.00061 stays 0.00061, 301.307 becomes 301. */
    private static String sig(double v) { return v == 0 ? "0" : new BigDecimal(v).round(new MathContext(3)).stripTrailingZeros().toPlainString(); }
    private static String fmtTime(double millis) { return millis < 1 ? sig(millis * 1000) + " \u00B5s" : sig(millis) + " ms"; }
    private static JPanel form(String title, String[] labels, JComponent[] comps) {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBorder(BorderFactory.createTitledBorder(title));
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        for (int i = 0; i < labels.length; i++) {
            GridBagConstraints g = new GridBagConstraints();
            g.gridy = i;
            g.insets = new Insets(2, 4, 2, 6);
            g.anchor = GridBagConstraints.WEST;
            p.add(new JLabel(labels[i]), g);
            g.gridx = 1;
            g.weightx = 1;
            g.fill = GridBagConstraints.HORIZONTAL;
            p.add(comps[i], g);
        }
        return p;
    }

    // ================================= inner classes =================================
    private static final class Run {
        final String name, error; final BenchmarkRecord rec; final Matrix c; final List<int[]> trace; final double maxErr;
        Run(String n, BenchmarkRecord r, Matrix c, List<int[]> t, double e, String err) { name = n; rec = r; this.c = c; trace = t; maxErr = e; error = err; }
    }

    /** Model of C: a value appears only once its region has been computed during the replay. */
    private class CModel extends AbstractTableModel {
        private boolean grid() { return resultC != null && resultC.rows <= SMALL && resultC.cols <= SMALL; }
        public int getRowCount() { return grid() ? resultC.rows : 0; }
        public int getColumnCount() { return grid() ? resultC.cols : 0; }
        public Object getValueAt(int r, int c) { return cellState(r, c) == 0 ? "" : fmt(resultC.data[r * resultC.cols + c]); }
    }

    /** A titled matrix grid. Matrices larger than SMALL are not shown (the title says so). */
    private final class MatrixView extends JPanel {
        private final JTable table;
        private final JLabel title = new JLabel("", SwingConstants.CENTER);
        private final JScrollPane scroll;
        MatrixView(String name, TableModel model) {
            super(new BorderLayout(0, 4));
            title.setText(name);
            title.setFont(title.getFont().deriveFont(Font.BOLD, 15f));
            table = new JTable(model);
            table.setTableHeader(null);
            table.setRowHeight(26);
            table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
            DefaultTableCellRenderer cell = new DefaultTableCellRenderer() {
                @Override public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
                    super.getTableCellRendererComponent(t, v, false, false, r, c);
                    if (model == cModel) {                  // finished cells teal, active region orange
                        int st = cellState(r, c);
                        setBackground(st == 2 ? CUR_BG : st == 1 ? DONE_BG : Color.WHITE);
                        setForeground(Color.BLACK);
                    }
                    return this;
                }
            };
            cell.setHorizontalAlignment(SwingConstants.CENTER);
            table.setDefaultRenderer(Object.class, cell);
            scroll = new JScrollPane(table);
            add(title, BorderLayout.NORTH);
            add(scroll);
            setPreferredSize(new Dimension(200, 250));
        }
        void stopEditing() { if (table.isEditing()) table.getCellEditor().stopCellEditing(); }

        /** Resizes an editable model to rows x cols (keeping values) and shows or hides the grid. */
        void show(TableModel model, int rows, int cols, String text) {
            boolean small = rows <= SMALL && cols <= SMALL;
            if (model instanceof DefaultTableModel && small) {
                DefaultTableModel m = (DefaultTableModel) model;
                stopEditing();
                m.setColumnCount(cols);
                m.setRowCount(rows);
                for (int i = 0; i < rows; i++)
                    for (int j = 0; j < cols; j++) if (m.getValueAt(i, j) == null) m.setValueAt("0", i, j);
            }
            for (int i = 0; small && i < table.getColumnCount(); i++) table.getColumnModel().getColumn(i).setPreferredWidth(54);
            title.setText(small ? text : text + " - not shown");
            scroll.setVisible(small);
        }
    }

    /** Draws C as a scaled grid: teal = computed, orange = region currently being computed. */
    private final class ProgressCanvas extends JPanel {
        ProgressCanvas() { setBackground(Color.WHITE); setPreferredSize(new Dimension(300, 240)); }
        @Override protected void paintComponent(Graphics g0) {
            super.paintComponent(g0);
            Graphics2D g = (Graphics2D) g0;
            FontMetrics fm = g.getFontMetrics();
            g.setColor(Color.GRAY);
            if (resultC == null) { g.drawString("Run an experiment to watch the regions of C being computed.", 20, getHeight() / 2); return; }
            int rows = resultC.rows, cols = resultC.cols, pad = 8;
            double s = Math.min((getWidth() - 2.0 * pad) / cols, (getHeight() - 2.0 * pad - fm.getHeight() - 6) / rows);
            if (s <= 0) return;
            int x0 = (int) ((getWidth() - cols * s) / 2), y0 = pad, w = (int) Math.round(cols * s), h = (int) Math.round(rows * s);
            g.setColor(new Color(0xF3F5F6));
            g.fillRect(x0, y0, w, h);
            long done = 0, total = (long) rows * cols;
            for (int e = 0; trace != null && e < shown && e < trace.size(); e++) {
                int[] t = trace.get(e);
                done += (long) (t[1] - t[0]) * (t[3] - t[2]);
                int xa = x0 + (int) Math.round(t[2] * s), ya = y0 + (int) Math.round(t[0] * s);
                g.setColor(e >= batchStart ? ORANGE : TEAL);
                g.fillRect(xa, ya, Math.max(1, x0 + (int) Math.round(t[3] * s) - xa), Math.max(1, y0 + (int) Math.round(t[1] * s) - ya));
            }
            g.setColor(GRAY);
            g.drawRect(x0, y0, w, h);
            String cap = String.format(Locale.ROOT, "%s: C is %dx%d, %d%% computed", replayName, rows, cols, done * 100 / total);
            g.drawString(cap, Math.max(pad, (getWidth() - fm.stringWidth(cap)) / 2), y0 + h + fm.getAscent() + 4);
        }
    }
    private static final class Card extends JPanel {
        private final JLabel value = new JLabel("-");
        Card(String title) {
            super(new GridLayout(2, 1));
            setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(0xB0BEC5)), new EmptyBorder(6, 10, 6, 10)));
            value.setFont(value.getFont().deriveFont(Font.BOLD, 17f));
            add(new JLabel(title));
            add(value);
        }
        void set(String v, Color c) { value.setText(v); value.setForeground(c); }
    }
    private static final class BarChart extends JPanel {
        private final String title;
        private String[] labels = new String[0];
        private double[] values = new double[0];
        BarChart(String title) { this.title = title; setBackground(Color.WHITE); setBorder(BorderFactory.createLineBorder(new Color(0xB0BEC5))); }
        void set(String[] l, double[] v) { labels = l; values = v; repaint(); }
        @Override protected void paintComponent(Graphics g0) {
            super.paintComponent(g0);
            Graphics2D g = (Graphics2D) g0;
            FontMetrics fm = g.getFontMetrics();
            g.setColor(GRAY);
            g.drawString(values.length == 0 ? title + ": no data yet - press RUN." : title, 10, 20);
            double max = 1e-12;
            for (double v : values) max = Math.max(max, v);
            int top = 40, bottom = getHeight() - 30, slot = (getWidth() - 20) / Math.max(1, values.length), bw = Math.min(90, slot * 2 / 3);
            for (int i = 0; i < values.length; i++) {
                int x = 10 + i * slot + (slot - bw) / 2, bh = (int) ((bottom - top) * values[i] / max);
                g.setColor(PALETTE[i % PALETTE.length]);
                g.fillRect(x, bottom - bh, bw, Math.max(bh, 1));
                g.setColor(GRAY);
                g.drawString(compact(values[i]), x + (bw - fm.stringWidth(compact(values[i]))) / 2, bottom - bh - 4);
                g.drawString(labels[i], x + (bw - fm.stringWidth(labels[i])) / 2, bottom + 16);
            }
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception ignored) { }
            new MatrixComputeLab().setVisible(true);
        });
    }
}