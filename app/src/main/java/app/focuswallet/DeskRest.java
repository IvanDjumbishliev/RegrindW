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
    private long outsideSince = -1;
    private boolean usingMotion;
    private boolean moved;

    DeskZone.Reading resolve(DeskZone.Reading camera, Motion motion, long now) {
        usingMotion = false;
        boolean freshMotion = motion.isFresh(now);
        if (restingSince >= 0 && (!freshMotion || !motion.flat() || motion.lastMovement() > restingSince)) {
            moved = freshMotion;
            clearPlacement();
            ignoreCameraThrough = lastCameraAt;
        }

        boolean freshCamera = camera.time() > ignoreCameraThrough && camera.time() > 0
                && now - camera.time() <= DeskZone.READING_MAX_AGE;
        if (freshCamera && camera.time() > lastCameraAt) {
            if (camera.position() != DeskZone.Position.OUTSIDE
                    || camera.time() - lastCameraAt > DeskZone.READING_MAX_AGE) outsideSince = -1;
            lastCameraAt = camera.time();
            switch (camera.position()) {
                case INSIDE -> {
                    moved = false;
                    candidateAt = camera.time();
                }
                case NEAR_DESK -> {
                    restingSince = -1;
                    candidateAt = freshMotion && motion.nearlyFlat() ? camera.time() : -1;
                }
                case OUTSIDE -> {
                    if (outsideSince < 0) outsideSince = camera.time();
                    if (camera.time() - outsideSince >= DeskZone.EXIT_CONFIRM_TIME) {
                        moved = true;
                        clearPlacement();
                    }
                }
                case SCANNING, READY_TO_PLACE -> clearPlacement();
                case TRACKING_LOST, MOVED -> { }
            }
        }
        if (restingSince < 0 && candidateAt >= 0 && now - candidateAt <= SET_DOWN_WINDOW
                && freshMotion && motion.flat() && now - motion.lastMovement() >= STILL_TIME) {
            restingSince = now;
            moved = false;
        }
        if (freshCamera && camera.position() != DeskZone.Position.TRACKING_LOST
                && !(camera.position() == DeskZone.Position.OUTSIDE && restingSince >= 0 && !moved)) {
            return camera;
        }
        if (restingSince >= 0) {
            usingMotion = true;
            return new DeskZone.Reading(DeskZone.Position.INSIDE, now);
        }
        DeskZone.Position position = moved ? DeskZone.Position.MOVED
                : (lastCameraAt < 0 && candidateAt < 0) || camera.position() == DeskZone.Position.SCANNING
                || camera.position() == DeskZone.Position.READY_TO_PLACE
                ? DeskZone.Position.SCANNING : DeskZone.Position.TRACKING_LOST;
        return new DeskZone.Reading(position, now);
    }

    boolean usingMotion() {
        return usingMotion;
    }

    void confirmPlacement(long at) {
        candidateAt = at;
    }

    void reset(long now) {
        clearPlacement();
        moved = false;
        usingMotion = false;
        lastCameraAt = -1;
        outsideSince = -1;
        ignoreCameraThrough = now;
    }

    private void clearPlacement() {
        candidateAt = -1;
        restingSince = -1;
    }
}
