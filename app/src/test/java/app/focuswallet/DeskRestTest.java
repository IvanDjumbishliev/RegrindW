package app.focuswallet;

import org.junit.Test;

import static app.focuswallet.DeskZone.Position.INSIDE;
import static app.focuswallet.DeskZone.Position.MOVED;
import static app.focuswallet.DeskZone.Position.OUTSIDE;
import static app.focuswallet.DeskZone.Position.TRACKING_LOST;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DeskRestTest {
    @Test public void coveredCameraCanHandOffFromLastInsidePoseToFlatRest() {
        DeskRest rest = new DeskRest();
        rest.resolve(read(INSIDE, 1000), motion(1000, 1000, false), 1000);
        assertEquals(INSIDE, rest.resolve(read(TRACKING_LOST, 1150), motion(2000, 1500, true), 2000).position());
        assertTrue(rest.usingMotion());
        assertEquals(INSIDE, rest.resolve(read(TRACKING_LOST, 1150), motion(5000, 1500, true), 5000).position());
    }

    @Test public void serviceHandoffWorksWhenCameraIsAlreadyOffAndPickupDoesNotRearmWithoutAr() {
        DeskRest rest = new DeskRest();
        rest.confirmPlacement(1000);
        var lost = read(TRACKING_LOST, 1100);
        assertEquals(INSIDE, rest.resolve(lost, motion(1600, 1000, true), 1600).position());
        assertEquals(MOVED, rest.resolve(lost, motion(2100, 2100, false), 2100).position());
        assertEquals(MOVED, rest.resolve(lost, motion(2800, 2250, true), 2800).position());
        assertEquals(INSIDE, rest.resolve(read(INSIDE, 2850), motion(2850, 2250, true), 2850).position());
    }

    @Test public void briefTrackingOutlierDoesNotDislodgeRestButSustainedOutsideDoes() {
        DeskRest rest = new DeskRest();
        rest.resolve(read(INSIDE, 1000), motion(1000, 400, true), 1000);
        assertEquals(INSIDE, rest.resolve(read(OUTSIDE, 1100), motion(1100, 400, true), 1100).position());
        assertEquals(INSIDE, rest.resolve(read(TRACKING_LOST, 1200), motion(1200, 400, true), 1200).position());
        rest.resolve(read(OUTSIDE, 1300), motion(1300, 400, true), 1300);
        assertEquals(OUTSIDE, rest.resolve(read(OUTSIDE, 1800), motion(1800, 400, true), 1800).position());
    }

    @Test public void alarmRequiresAnExitAndStopsOnReturn() {
        DeskZone.Alert alert = new DeskZone.Alert(1000);
        alert.observe(read(TRACKING_LOST, 1200));
        assertFalse(alert.isInside(4000));
        assertFalse(alert.shouldSound(4000));
        alert.observe(read(MOVED, 4100));
        assertFalse(alert.shouldSound(4200));
        assertTrue(alert.shouldSound(4600));
        alert.observe(read(INSIDE, 4700));
        assertFalse(alert.shouldSound(4700));
    }

    private static DeskZone.Reading read(DeskZone.Position position, long time) {
        return new DeskZone.Reading(position, time);
    }

    private static DeskRest.Motion motion(long time, long lastMovement, boolean flat) {
        return new DeskRest.Motion(time, lastMovement, flat, flat);
    }
}
