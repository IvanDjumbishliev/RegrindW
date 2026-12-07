package app.focuswallet;

/** Keeps a visually confirmed placement while the phone rests flat over its rear camera. */
final class DeskRest {
    private static final long SET_DOWN_WINDOW = 2500;
    private static final long STILL_TIME = 450;
    private static final long SENSOR_MAX_AGE = 350;

    record Motion(long time, long lastMovement, boolean nearlyFlat, boolean flat) {
        boolean isFresh(long now) {
            return time >= 0 && now - time <= SENSOR_MAX_AGE;
        }
    }

    private long lastCameraAt = -1;
    private long ignoreCameraThrough = -1;
    private long candidateAt = -1;
    private long restingSince = -1;
    private boolean usingMotion;

    DeskZone.Reading resolve(DeskZone.Reading camera, Motion motion, long now) {
        usingMotion = false;
        boolean freshMotion = motion.isFresh(now);
        if (restingSince >= 0 && (!freshMotion || !motion.flat() || motion.lastMovement() > restingSince)) {
            clearPlacement();
            ignoreCameraThrough = lastCameraAt;
        }

        boolean freshCamera = camera.time() > ignoreCameraThrough && camera.time() > 0
                && now - camera.time() <= DeskZone.READING_MAX_AGE;
        if (freshCamera && camera.time() > lastCameraAt) {
            lastCameraAt = camera.time();
            switch (camera.position()) {
                case INSIDE -> candidateAt = freshMotion && motion.nearlyFlat() ? camera.time() : -1;
                case NEAR_DESK -> {
                    restingSince = -1;
                    candidateAt = freshMotion && motion.nearlyFlat() ? camera.time() : -1;
                }
                case OUTSIDE, SCANNING, READY_TO_PLACE -> clearPlacement();
                case TRACKING_LOST -> { }
            }
        }
        if (freshCamera && camera.position() != DeskZone.Position.TRACKING_LOST) return camera;

        if (restingSince < 0 && candidateAt >= 0 && now - candidateAt <= SET_DOWN_WINDOW
                && freshMotion && motion.flat() && now - motion.lastMovement() >= STILL_TIME) {
            restingSince = now;
        }
        if (restingSince >= 0) {
            usingMotion = true;
            return new DeskZone.Reading(DeskZone.Position.INSIDE, now);
        }
        DeskZone.Position position = lastCameraAt < 0 || camera.position() == DeskZone.Position.SCANNING
                || camera.position() == DeskZone.Position.READY_TO_PLACE
                ? DeskZone.Position.SCANNING : DeskZone.Position.TRACKING_LOST;
        return new DeskZone.Reading(position, now);
    }

    boolean usingMotion() {
        return usingMotion;
    }

    void reset(long now) {
        clearPlacement();
        usingMotion = false;
        lastCameraAt = -1;
        ignoreCameraThrough = now;
    }

    private void clearPlacement() {
        candidateAt = -1;
        restingSince = -1;
    }
}
