package app.focuswallet;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;
import android.view.accessibility.AccessibilityEvent;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public final class AppBlockerService extends AccessibilityService {
    private static boolean connected;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresh = this::refreshBlock;
    private final SharedPreferences.OnSharedPreferenceChangeListener preferenceListener =
            (preferences, key) -> schedule(0);
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            refreshBlock();
        }
    };

    private WalletStore store;
    private WindowManager windows;
    private PowerManager power;
    private KeyguardManager keyguard;
    private String foreground;
    private String shownPackage;
    private ScrollView overlay;
    private boolean registered;

    static boolean isConnected() {
        return connected;
    }

    @Override protected void onServiceConnected() {
        if (registered) return;
        store = WalletStore.get(this);
        windows = getSystemService(WindowManager.class);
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
                && !DeskFocusActivity.class.getName().equals(windowClass)) {
            // Accessibility events from the block screen itself are not app switches.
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

    private void refreshBlock() {
        handler.removeCallbacks(refresh);
        if (!registered || !power.isInteractive() || keyguard.isKeyguardLocked() || foreground == null
                || !store.blocked().contains(foreground)
                || LaunchableApps.protectedPackages(this).contains(foreground)) {
            hideBlock();
            return;
        }

        Wallet.Timer unlock = store.current().unlock;
        if (unlock != null) {
            long remaining = unlock.remaining(store.clock());
            if (remaining > 0) {
                hideBlock();
                schedule(remaining);
                return;
            }
        }
        if (!foreground.equals(shownPackage)) {
            hideBlock();
            showBlock(foreground);
        }
    }

    private void showBlock(String appPackage) {
        String label = appPackage;
        try {
            label = getPackageManager().getApplicationInfo(appPackage, 0)
                    .loadLabel(getPackageManager()).toString();
        } catch (android.content.pm.PackageManager.NameNotFoundException ignored) {
            // The package may have been removed just after the window event.
        }

        ScrollView cover = new ScrollView(this);
        cover.setFillViewport(true);
        cover.setBackgroundColor(Ui.BACKGROUND);
        LinearLayout panel = Ui.column(this);
        panel.setGravity(Gravity.CENTER);
        Ui.pad(panel, 24, 24, 24, 24);
        cover.addView(panel);

        TextView mark = Ui.eyebrow(this, "FOCUS WALLET  /  APP LOCKED", Ui.LIME);
        mark.setGravity(Gravity.CENTER);
        panel.addView(mark);
        Ui.gap(panel, 14);
        TextView title = Ui.text(this, label + " is locked", 32, Ui.INK, true);
        title.setGravity(Gravity.CENTER);
        panel.addView(title);
        Ui.gap(panel, 10);
        TextView message = Ui.text(this, "Earn credits by focusing, then spend them to open your locked apps.",
                16, Ui.MUTED, false);
        message.setGravity(Gravity.CENTER);
        panel.addView(message);
        Ui.gap(panel, 24);
        panel.addView(Ui.button(this, "Open Focus Wallet", true, () -> {
            Intent openWallet = DeskFocusAlarmService.active() ? DeskFocusActivity.resumeIntent(this)
                    : new Intent(this, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(openWallet);
        }));
        Ui.gap(panel, 8);
        panel.addView(Ui.button(this, "Go to Home screen", false, () ->
                performGlobalAction(GLOBAL_ACTION_HOME)));

        WindowManager.LayoutParams layout = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM,
                PixelFormat.OPAQUE);
        layout.setTitle("Focus Wallet app lock");
        if (Build.VERSION.SDK_INT >= 30) {
            // This window sits above the system bars, so reserve their space explicitly.
            WindowMetrics metrics = windows.getCurrentWindowMetrics();
            Rect bounds = metrics.getBounds();
            Insets reserved = metrics.getWindowInsets().getInsetsIgnoringVisibility(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            layout.setFitInsetsTypes(0);
            layout.gravity = Gravity.TOP | Gravity.LEFT;
            layout.x = reserved.left;
            layout.y = reserved.top;
            layout.width = bounds.width() - reserved.left - reserved.right;
            layout.height = bounds.height() - reserved.top - reserved.bottom;
        }
        if (Build.VERSION.SDK_INT >= 28) cover.setAccessibilityPaneTitle("App locked by Focus Wallet");
        try {
            windows.addView(cover, layout);
            overlay = cover;
            shownPackage = appPackage;
        } catch (WindowManager.BadTokenException ignored) {
            // Android can withdraw the window token while disconnecting the service.
        }
    }

    private void hideBlock() {
        if (overlay != null) {
            windows.removeViewImmediate(overlay);
            overlay = null;
        }
        shownPackage = null;
    }

    @Override public void onInterrupt() {
        // No spoken or haptic feedback to interrupt.
    }

    @Override public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        hideBlock();
        refreshBlock();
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
        hideBlock();
        foreground = null;
        if (registered) {
            unregisterReceiver(screen);
            store.removeListener(preferenceListener);
        }
        registered = false;
        connected = false;
    }
}
