package com.papanotes.capture;

/** Experimental energy gate, deliberately not called speech recognition. */
final class Endpoint {
    private final int threshold;
    private long loudMillis, lastLoud;
    private boolean heard;
    Endpoint(int threshold) { this.threshold = threshold; }
    String update(long elapsed, int rms, long frameMillis) {
        if (rms >= threshold) {
            loudMillis += frameMillis; lastLoud = elapsed;
            if (loudMillis >= 300) heard = true;
        }
        if (elapsed >= 6000) return "duration-limit";
        return null;
    }
    boolean heard() { return heard; }
}
