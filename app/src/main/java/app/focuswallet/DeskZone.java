package app.focuswallet;

final class DeskZone {
    static final Size DEFAULT_SIZE = new Size(28, 38, 24);
    static final long PLACEMENT_TIME = 1600;
    static final long READING_MAX_AGE = 600;

    record Size(int widthCm, int depthCm, int heightCm) {
        float widthMeters() { return widthCm / 100f; }
        float depthMeters() { return depthCm / 100f; }
        float heightMeters() { return heightCm / 100f; }

        boolean contains(float x, float y, float z, boolean alreadyInside) {
            float widthMargin = edgeMargin(widthMeters(), .16f, alreadyInside);
            float depthMargin = edgeMargin(depthMeters(), .20f, alreadyInside);
            float heightMargin = edgeMargin(heightMeters(), .12f, alreadyInside);
            return Math.abs(x) <= widthMeters() / 2 + widthMargin
                    && Math.abs(z) <= depthMeters() / 2 + depthMargin
                    && y >= -0.035f - heightMargin && y <= heightMeters() + heightMargin;
        }

        private static float edgeMargin(float dimension, float standardThreshold, boolean alreadyInside) {
            return alreadyInside ? .02f * Math.min(1f, dimension / standardThreshold) : 0f;
        }

        boolean justAbove(float x, float y, float z) {
            return y > heightMeters() && y <= heightMeters() + .18f
                    && Math.abs(x) <= widthMeters() / 2 && Math.abs(z) <= depthMeters() / 2;
        }
    }

    record Reading(Position position, long time) {}

    enum Position { SCANNING, READY_TO_PLACE, OUTSIDE, NEAR_DESK, INSIDE, TRACKING_LOST }

    static final class Alert {
        private long lastInside;
        private Reading latest;

        Alert(long startedAt) {
            lastInside = startedAt;
            latest = new Reading(Position.INSIDE, startedAt);
        }

        void observe(Reading reading) {
            if (reading == null || reading.time() < latest.time()) return;
            latest = reading;
            if (reading.position() == Position.INSIDE) lastInside = reading.time();
        }

        boolean isInside(long now) {
            return latest.position() == Position.INSIDE && now - lastInside <= READING_MAX_AGE;
        }

        long lastInsideAt() {
            return lastInside;
        }

        boolean shouldSound(long now) {
            long delay = latest.position() == Position.OUTSIDE || latest.position() == Position.NEAR_DESK
                    ? 450 : 2500;
            return now - lastInside >= delay;
        }
    }
}
