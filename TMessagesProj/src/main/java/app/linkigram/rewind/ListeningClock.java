package app.linkigram.rewind;

/** Credit elapsed wall time only while the player position advances normally. */
final class ListeningClock {
    private long position = -1;
    private long lastTime;
    private long pending;

    void sample(long now, long mediaTime) {
        long elapsed = now - lastTime;
        long moved = mediaTime - position;
        if (position >= 0 && elapsed >= 0 && elapsed <= 3500 && moved > 0 && moved <= elapsed * 4 + 250) {
            pending += elapsed;
        }
        if (position != mediaTime || elapsed >= 500) {
            lastTime = now;
            position = mediaTime;
        }
    }

    long drain(boolean force) {
        if (!force && pending < 15000) return 0;
        long elapsed = pending;
        pending = 0;
        return elapsed;
    }
}
