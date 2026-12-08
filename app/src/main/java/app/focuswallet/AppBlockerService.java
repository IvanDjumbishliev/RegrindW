package app.focuswallet;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;

import java.util.Collections;

public final class AppBlockerService extends AccessibilityService {
    private static boolean connected;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresh = this::refreshBlock;
    private final Runnable checkRedirect = this::goHomeIfStillLocked;
    private final SharedPreferences.OnSharedPreferenceChangeListener preferenceListener =
            (preferences, key) -> schedule(0);
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            refreshBlock();
        }
    };

    private WalletStore store;
    private PowerManager power;
    private KeyguardManager keyguard;
    private String foreground;
    private String redirectTarget;
    private boolean registered;

    static boolean isConnected() {
        return connected;
    }

    @Override protected void onServiceConnected() {
        if (registered) return;
        store = WalletStore.get(this);
        power = getSystemService(PowerManager.class);
        keyguard = getSystemService(KeyguardManager.class);
        store.addListener(preferenceListener);

        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        registerReceiver(screen, filter);
        registered = true;
        connected = true;
        refreshBlock();
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (!registered || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                || event.getPackageName() == null) return;

        String packageName = event.getPackageName().toString();
        String windowClass = event.getClassName() == null ? "" : event.getClassName().toString();
        if (getPackageName().equals(packageName) && !MainActivity.class.getName().equals(windowClass)
                && !DeskFocusActivity.class.getName().equals(windowClass)
                && !BlockScreenActivity.class.getName().equals(windowClass)
                && !windowClass.startsWith("app.focuszone.")) {
            // Events from our dialogs and views do not signal app switches.
            return;
        }
        if (foreground != null && store.blocked().contains(foreground) && isKeyboard(packageName)) {
            // Opening the keyboard does not change which app owns the screen.
            return;
        }
        foreground = packageName;
        refreshBlock();
    }

    private boolean isKeyboard(String packageName) {
        String inputMethod = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        ComponentName keyboard = inputMethod == null ? null : ComponentName.unflattenFromString(inputMethod);
        return keyboard != null && packageName.equals(keyboard.getPackageName());
    }

    private void schedule(long delay) {
        handler.removeCallbacks(refresh);
        handler.postDelayed(refresh, delay);
    }

    private boolean isBlockingTarget() {
        return registered && power.isInteractive() && !keyguard.isKeyguardLocked() && foreground != null
                && store.blocked().contains(foreground)
                && !LaunchableApps.protectedPackages(this).contains(foreground);
    }

    private void refreshBlock() {
        handler.removeCallbacks(refresh);
        if (!isBlockingTarget()) {
            clearRedirect();
            return;
        }
        long remaining = store.unlockRemaining();
        if (remaining > 0) {
            clearRedirect();
            schedule(remaining);
            return;
        }
        if (foreground.equals(redirectTarget)) return;
        clearRedirect();
        redirectTarget = foreground;
        LockedMedia.pause(this, Collections.singleton(foreground));
        try {
            startActivity(BlockScreenActivity.show(this, foreground));
            handler.postDelayed(checkRedirect, 800);
        } catch (SecurityException ignored) {
            goHomeIfStillLocked();
        }
    }

    private void goHomeIfStillLocked() {
        // Android may silently deny a foreground launch. Leave the blocked app in that case.
        if (redirectTarget != null && redirectTarget.equals(foreground)
                && isBlockingTarget() && store.unlockRemaining() == 0) {
            performGlobalAction(GLOBAL_ACTION_HOME);
        }
        clearRedirect();
    }

    private void clearRedirect() {
        handler.removeCallbacks(checkRedirect);
        redirectTarget = null;
    }

    @Override public void onInterrupt() {
        // No spoken or haptic feedback to interrupt.
    }

    @Override public boolean onUnbind(Intent intent) {
        disconnect();
        return super.onUnbind(intent);
    }

    @Override public void onDestroy() {
        disconnect();
        super.onDestroy();
    }

    private void disconnect() {
        handler.removeCallbacks(refresh);
        clearRedirect();
        foreground = null;
        if (registered) {
            unregisterReceiver(screen);
            store.removeListener(preferenceListener);
        }
        registered = false;
        connected = false;
    }
}
