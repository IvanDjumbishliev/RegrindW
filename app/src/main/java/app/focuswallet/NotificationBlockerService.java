package app.focuswallet;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class NotificationBlockerService extends NotificationListenerService {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresh = this::refreshLockedApps;
    private final SharedPreferences.OnSharedPreferenceChangeListener walletChanged =
            (preferences, key) -> {
                // Run after WalletStore publishes the committed snapshot.
                handler.removeCallbacks(refresh);
                handler.post(refresh);
            };
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            refreshLockedApps();
        }
    };

    private WalletStore store;

    @Override public void onListenerConnected() {
        if (store == null) {
            store = WalletStore.get(this);
            store.addListener(walletChanged);
            registerReceiver(screen, new IntentFilter(Intent.ACTION_SCREEN_ON));
        }
        refreshLockedApps();
    }

    @Override public void onNotificationPosted(StatusBarNotification notification) {
        if (store == null || !store.blocked().contains(notification.getPackageName())
                || store.unlockRemaining() > 0) return;
        if (!LaunchableApps.protectedPackages(this).contains(notification.getPackageName())) {
            dismiss(new String[] {notification.getKey()});
        }
    }

    private void refreshLockedApps() {
        handler.removeCallbacks(refresh);
        if (store == null || store.blocked().isEmpty()) return;

        long remaining = store.unlockRemaining();
        if (remaining > 0) {
            handler.postDelayed(refresh, remaining);
            return;
        }

        Set<String> selected = store.blocked();
        LockedMedia.pause(this, selected);
        dismissActiveNotifications(selected);
    }

    private void dismissActiveNotifications(Set<String> selected) {
        StatusBarNotification[] active;
        try {
            active = getActiveNotifications();
        } catch (SecurityException ignored) {
            // Access may have been revoked just before this callback.
            return;
        }
        if (active == null || active.length == 0) return;
        Set<String> protectedPackages = LaunchableApps.protectedPackages(this);
        List<String> toDismiss = new ArrayList<>();
        for (StatusBarNotification notification : active) {
            String packageName = notification.getPackageName();
            if (selected.contains(packageName) && !protectedPackages.contains(packageName)) {
                toDismiss.add(notification.getKey());
            }
        }
        if (!toDismiss.isEmpty()) dismiss(toDismiss.toArray(new String[0]));
    }

    private void dismiss(String[] keys) {
        try {
            cancelNotifications(keys);
        } catch (SecurityException ignored) {
            // Android can revoke notification access at any time.
        }
    }

    @Override public void onListenerDisconnected() {
        disconnect();
    }

    @Override public void onDestroy() {
        disconnect();
        super.onDestroy();
    }

    private void disconnect() {
        handler.removeCallbacks(refresh);
        if (store == null) return;
        unregisterReceiver(screen);
        store.removeListener(walletChanged);
        store = null;
    }
}
