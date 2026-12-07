package app.focuswallet;

final class DeskZone {
    static final float HALF_WIDTH = 0.14f;
    static final float HALF_LENGTH = 0.19f;
    static final float HEIGHT = 0.24f;
    static final long PLACEMENT_TIME = 1600;

    record Reading(Position position, long time) {}

    enum Position { SCANNING, READY_TO_PLACE, OUTSIDE, INSIDE, TRACKING_LOST }

    static boolean contains(float x, float y, float z, boolean alreadyInside) {
        float margin = alreadyInside ? 0.02f : 0f;
        return Math.abs(x) <= HALF_WIDTH + margin && Math.abs(z) <= HALF_LENGTH + margin
                && y >= -0.035f - margin && y <= HEIGHT + margin;
    }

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

        boolean shouldSound(long now) {
            long delay = latest.position() == Position.OUTSIDE ? 450 : 2500;
            return now - lastInside >= delay;
        }
    }
}
