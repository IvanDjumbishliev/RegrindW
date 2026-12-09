package app.focuswallet;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.util.Log;

public final class DeskFocusAlarmService extends Service {
    private static final String STOP = "app.focuswallet.END_DESK_FOCUS";
    private static final String CHANNEL = "desk_focus";
    private static final String SESSION_ID = "desk_session_id";
    private static final String PLACED_AT = "desk_placed_at";
    private static final int NOTICE_ID = 12;

    // Both the activity and the service exchange readings on the main thread.
    private static long readingSessionId;
    private static DeskZone.Reading reading;
    private static DeskZone.Reading resolved;
    private static boolean restingOnSensors;
    private static long activeSessionId;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::checkPosition;
    private WalletStore store;
    private DeskZone.Alert alert;
    private final DeskRest deskRest = new DeskRest();
    private DeskMotion motion;
    private PowerManager.WakeLock cpuLock;
    private long renewAt;
    private ToneGenerator tone;
    private long lastPulse;
    private boolean sounding;
    private boolean audioUnavailable;
    private Vibrator vibrator;
    private boolean vibrating;
    private long lastVibration;

    static boolean active() {
        return activeSessionId != 0;
    }

    static void report(long sessionId, DeskZone.Reading position) {
        if (sessionId == readingSessionId && reading != null && position.time() < reading.time()) return;
        readingSessionId = sessionId;
        reading = position;
    }

    static DeskZone.Reading position(long sessionId) {
        return sessionId == activeSessionId ? resolved : null;
    }

    static boolean usingMotion(long sessionId) {
        return sessionId == activeSessionId && restingOnSensors;
    }

    static void start(Context context, long sessionId, long placedAt) {
        context.startForegroundService(new Intent(context, DeskFocusAlarmService.class)
                .putExtra(SESSION_ID, sessionId)
                .putExtra(PLACED_AT, placedAt));
    }

    static void stop(Context context, long sessionId) {
        if (sessionId == activeSessionId) context.stopService(new Intent(context, DeskFocusAlarmService.class));
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        store = WalletStore.get(this);
        if (intent == null) return START_NOT_STICKY;
        long sessionId = intent.getLongExtra(SESSION_ID, 0);
        if (STOP.equals(intent.getAction())) {
            if (sessionId != activeSessionId) {
                if (!active()) stopSelf();
                return START_NOT_STICKY;
            }
            store.change((wallet, clock) -> wallet.matchesDeskSession(sessionId) && wallet.cancelFocus());
            stopSelf();
            return START_NOT_STICKY;
        }
        if (sessionId == activeSessionId && alert != null) return START_NOT_STICKY;
        if (!store.current().matchesDeskSession(sessionId)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        activeSessionId = sessionId;
        long now = SystemClock.elapsedRealtime();
        alert = new DeskZone.Alert(now);
        deskRest.reset(0);
        deskRest.confirmPlacement(intent.getLongExtra(PLACED_AT, now));
        Notification notification = makeNotification(sessionId);
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTICE_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTICE_ID, notification);
        }
        motion = new DeskMotion(this);
        motion.start();
        vibrator = deskVibrator();
        cpuLock = getSystemService(PowerManager.class).newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK, getPackageName() + ":walletDeskFocus");
        cpuLock.setReferenceCounted(false);
        checkPosition();
        return START_NOT_STICKY;
    }

    private void checkPosition() {
        handler.removeCallbacks(tick);
        Wallet wallet = store.current();
        if (!wallet.matchesDeskSession(activeSessionId)) {
            silence();
            stopSelf();
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (now >= renewAt) {
            cpuLock.acquire(60_000L);
            renewAt = now + 30_000L;
        }
        DeskZone.Reading camera = readingSessionId == activeSessionId && reading != null
                ? reading : new DeskZone.Reading(DeskZone.Position.TRACKING_LOST, 0);
        resolved = deskRest.resolve(camera, motion.reading(), now);
        restingOnSensors = deskRest.usingMotion();
        alert.observe(resolved);
        if (updateClock(wallet, now)) {
            silence();
            stopSelf();
            return;
        }

        if (!alert.shouldSound(now)) {
            silence();
        } else {
            alertMovement(now);
        }
        handler.postDelayed(tick, 150);
    }

    @SuppressWarnings("deprecation")
    private Vibrator deskVibrator() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibratorManager manager = getSystemService(VibratorManager.class);
            return manager == null ? null : manager.getDefaultVibrator();
        }
        return getSystemService(Vibrator.class);
    }

    @SuppressWarnings("deprecation")
    private void alertMovement(long now) {
        if (vibrator != null && (!vibrating || now - lastVibration >= 3500)) {
            // Leave time for the sensors to recognize stillness between vibration bursts.
            try {
                vibrator.vibrate(VibrationEffect.createWaveform(new long[] {0, 180, 90, 180}, -1),
                        new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
                vibrating = true;
                lastVibration = now;
            } catch (RuntimeException error) {
                vibrator = null;
                Log.w("DeskFocus", "Movement alert vibration is unavailable", error);
            }
        }
        if (!audioUnavailable && (!sounding || now - lastPulse >= 700)) {
            try {
                if (tone == null) tone = new ToneGenerator(AudioManager.STREAM_MUSIC, 55);
                tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 430);
                lastPulse = now;
                sounding = true;
            } catch (RuntimeException error) {
                audioUnavailable = true;
                Log.w("DeskFocus", "Movement alert audio is unavailable", error);
            }
        }
    }

    private boolean updateClock(Wallet wallet, long now) {
        long id = activeSessionId;
        long lastInside = alert.lastInsideAt();
        if (!alert.isInside(now)) {
            if (!wallet.deskSession.paused()) {
                store.change((current, clock) -> current.pauseDeskFocus(id, lastInside, clock));
            }
        } else if (wallet.deskSession.paused()) {
            store.change((current, clock) -> current.resumeDeskFocus(id, clock));
        } else if (lastInside >= wallet.focus.deadline()) {
            return store.change((current, clock) -> current.completeDeskFocus(id, lastInside, clock));
        } else if (wallet.hasFocusCreditsDue(lastInside)) {
            store.change((current, clock) -> current.creditDeskFocus(id, lastInside, clock));
        }
        return false;
    }

    private void silence() {
        if (sounding && tone != null) tone.stopTone();
        sounding = false;
        if (vibrating && vibrator != null) vibrator.cancel();
        vibrating = false;
    }

    private Notification makeNotification(long sessionId) {
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL, "Desk Focus",
                NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, DeskFocusActivity.resumeIntent(this),
                PendingIntent.FLAG_IMMUTABLE);
        Intent stopIntent = new Intent(this, DeskFocusAlarmService.class).setAction(STOP)
                .putExtra(SESSION_ID, sessionId);
        PendingIntent stop = PendingIntent.getService(this, 0, stopIntent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_wallet)
                .setContentTitle("Desk Focus is active")
                .setContentText("Keep your phone inside the rectangle.")
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "End session", stop).build())
                .build();
    }

    @Override public IBinder onBind(Intent intent) {
        return null;
    }

    @Override public void onDestroy() {
        handler.removeCallbacks(tick);
        if (motion != null) motion.stop();
        if (cpuLock != null && cpuLock.isHeld()) cpuLock.release();
        silence();
        if (tone != null) tone.release();
        activeSessionId = 0;
        reading = null;
        resolved = null;
        restingOnSensors = false;
        super.onDestroy();
    }
}
