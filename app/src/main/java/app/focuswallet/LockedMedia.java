package app.focuswallet;

import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Build;

import java.util.Set;

final class LockedMedia {
    static void pause(Context context, Set<String> packages) {
        ComponentName listener = new ComponentName(context, NotificationBlockerService.class);
        if (Build.VERSION.SDK_INT >= 27 && !context.getSystemService(NotificationManager.class)
                .isNotificationListenerAccessGranted(listener)) return;

        MediaSessionManager manager = context.getSystemService(MediaSessionManager.class);
        Set<String> protectedPackages = LaunchableApps.protectedPackages(context);
        try {
            for (MediaController controller : manager.getActiveSessions(listener)) {
                String packageName = controller.getPackageName();
                if (!packages.contains(packageName) || protectedPackages.contains(packageName)) continue;

                PlaybackState state = controller.getPlaybackState();
                if (state != null && isPlaying(state)
                        && (state.getActions() & (PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE)) != 0) {
                    controller.getTransportControls().pause();
                }
            }
        } catch (SecurityException ignored) {
            // Media controls require the optional Notification access grant.
        }
    }

    private static boolean isPlaying(PlaybackState state) {
        return switch (state.getState()) {
            case PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING,
                 PlaybackState.STATE_CONNECTING, PlaybackState.STATE_FAST_FORWARDING,
                 PlaybackState.STATE_REWINDING, PlaybackState.STATE_SKIPPING_TO_NEXT,
                 PlaybackState.STATE_SKIPPING_TO_PREVIOUS, PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM -> true;
            default -> false;
        };
    }
}
