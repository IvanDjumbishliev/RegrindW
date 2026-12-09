package app.focuswallet;

final class DeskZone {
    static final Size DEFAULT_SIZE = new Size(28, 38, 24);
    static final long PLACEMENT_TIME = 1600;
    static final long READING_MAX_AGE = 600;
    static final long EXIT_CONFIRM_TIME = 450;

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

    enum Position { SCANNING, READY_TO_PLACE, OUTSIDE, NEAR_DESK, INSIDE, TRACKING_LOST, MOVED }

    static final class Alert {
        private long lastInside;
        private long exitSince = -1;
        private Reading latest;

        Alert(long startedAt) {
            lastInside = startedAt;
            latest = new Reading(Position.INSIDE, startedAt);
        }

        void observe(Reading reading) {
            if (reading == null || reading.time() < latest.time()) return;
            latest = reading;
            if (reading.position() == Position.INSIDE) lastInside = reading.time();
            if (isExit(reading.position())) {
                if (exitSince < 0) exitSince = reading.time();
            } else {
                exitSince = -1;
            }
        }

        boolean isInside(long now) {
            boolean recentlyInside = now - lastInside <= READING_MAX_AGE;
            return recentlyInside && (latest.position() == Position.INSIDE
                    || latest.position() == Position.TRACKING_LOST);
        }

        long lastInsideAt() {
            return lastInside;
        }

        boolean shouldSound(long now) {
            return exitSince >= 0 && now - exitSince >= EXIT_CONFIRM_TIME;
        }

        private static boolean isExit(Position position) {
            return position == Position.OUTSIDE || position == Position.NEAR_DESK
                    || position == Position.MOVED;
        }
    }
}
