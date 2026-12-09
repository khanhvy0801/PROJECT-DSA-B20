package model;

public interface ProgressListener {
    ProgressListener NONE = (r0, r1, c0, c1) -> { };

    //the region of C that has just been computed: rows [r0, r1), columns [c0, c1)
    void onRegionComputed(int r0, int r1, int c0, int c1);
}
