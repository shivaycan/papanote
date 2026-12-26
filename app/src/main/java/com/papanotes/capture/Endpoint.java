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
        if (elapsed >= 60000) return "duration-limit";
        if (!heard && elapsed >= 8000) return "no-speech-detected";
        if (heard && elapsed-lastLoud >= 1200) return "silence";
        return null;
    }
    boolean heard() { return heard; }
}
