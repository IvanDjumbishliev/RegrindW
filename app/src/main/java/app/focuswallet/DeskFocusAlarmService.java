package app.focuswallet;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

public final class DeskFocusAlarmService extends Service {
    private static final String STOP = "app.focuswallet.END_DESK_FOCUS";
    private static final String CHANNEL = "desk_focus";
    private static final String DEADLINE = "deadline";
    private static final int NOTICE_ID = 12;

    // Both the activity and the service exchange readings on the main thread.
    private static long readingDeadline;
    private static DeskZone.Reading reading;
    private static long activeDeadline;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::checkPosition;
    private WalletStore store;
    private DeskZone.Alert alert;
    private ToneGenerator tone;
    private long lastPulse;
    private boolean sounding;
    private boolean audioUnavailable;

    static boolean active() {
        return activeDeadline != 0;
    }

    static void report(long deadline, DeskZone.Reading position) {
        readingDeadline = deadline;
        reading = position;
    }

    static void start(Context context, long deadline) {
        context.startForegroundService(new Intent(context, DeskFocusAlarmService.class)
                .putExtra(DEADLINE, deadline));
    }

    static void stop(Context context, long deadline) {
        if (deadline == activeDeadline) context.stopService(new Intent(context, DeskFocusAlarmService.class));
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        store = WalletStore.get(this);
        if (intent == null) return START_NOT_STICKY;
        long deadline = intent.getLongExtra(DEADLINE, 0);
        if (STOP.equals(intent.getAction())) {
            if (deadline != activeDeadline) {
                if (!active()) stopSelf();
                return START_NOT_STICKY;
            }
            if (matchesFocus(deadline)) store.change((wallet, clock) -> wallet.cancelFocus());
            stopSelf();
            return START_NOT_STICKY;
        }
        activeDeadline = deadline;
        alert = new DeskZone.Alert(SystemClock.elapsedRealtime());
        Notification notification = makeNotification(deadline);
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTICE_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTICE_ID, notification);
        }
        checkPosition();
        return START_NOT_STICKY;
    }

    private boolean matchesFocus(long deadline) {
        Wallet.Timer focus = store.current().focus;
        return focus != null && focus.deadline() == deadline;
    }

    private void checkPosition() {
        handler.removeCallbacks(tick);
        if (!matchesFocus(activeDeadline)) {
            silence();
            stopSelf();
            return;
        }
        if (readingDeadline == activeDeadline) alert.observe(reading);
        long now = SystemClock.elapsedRealtime();
        if (!alert.shouldSound(now)) {
            silence();
        } else if (!audioUnavailable && (!sounding || now - lastPulse >= 700)) {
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
        handler.postDelayed(tick, 150);
    }

    private void silence() {
        if (sounding && tone != null) tone.stopTone();
        sounding = false;
    }

    private Notification makeNotification(long deadline) {
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL, "Desk Focus",
                NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, DeskFocusActivity.resumeIntent(this),
                PendingIntent.FLAG_IMMUTABLE);
        Intent stopIntent = new Intent(this, DeskFocusAlarmService.class).setAction(STOP)
                .putExtra(DEADLINE, deadline);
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
        silence();
        if (tone != null) tone.release();
        activeDeadline = 0;
        reading = null;
        super.onDestroy();
    }
}
