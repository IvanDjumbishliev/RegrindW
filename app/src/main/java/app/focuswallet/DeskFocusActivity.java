package app.focuswallet;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.media.AudioManager;
import android.net.Uri;
import android.opengl.GLSurfaceView;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;

import com.google.ar.core.ArCoreApk;
import com.google.ar.core.Config;
import com.google.ar.core.Session;
import com.google.ar.core.exceptions.CameraNotAvailableException;
import com.google.ar.core.exceptions.FatalException;
import com.google.ar.core.exceptions.UnavailableException;

import java.util.Locale;

public final class DeskFocusActivity extends Activity {
    private static final String MINUTES = "minutes";
    private static final String WIDTH = "desk_width_cm";
    private static final String DEPTH = "desk_depth_cm";
    private static final String HEIGHT = "desk_height_cm";
    private static final int CAMERA_REQUEST = 7;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::refreshDesk;
    private WalletStore store;
    private GLSurfaceView preview;
    private DeskArRenderer renderer;
    private DeskMotion motion;
    private final DeskRest deskRest = new DeskRest();
    private DeskZone.Size zoneSize;
    private Session session;
    private TextView title;
    private TextView details;
    private Button action;
    private Button resize;
    private boolean cameraRunning;
    private boolean installRequested;
    private boolean permissionRequested;
    private boolean visible;
    private boolean complete;
    private boolean resizing;
    private long insideSince;
    private long sessionId;
    private int minutes;

    static Intent createIntent(Context context, int minutes) {
        return new Intent(context, DeskFocusActivity.class).putExtra(MINUTES, minutes);
    }

    static Intent resumeIntent(Context context) {
        return new Intent(context, DeskFocusActivity.class).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        store = WalletStore.get(this);
        motion = new DeskMotion(this);
        SharedPreferences preferences = getPreferences(MODE_PRIVATE);
        DeskZone.Size standard = DeskZone.DEFAULT_SIZE;
        zoneSize = new DeskZone.Size(preferences.getInt(WIDTH, standard.widthCm()),
                preferences.getInt(DEPTH, standard.depthCm()), preferences.getInt(HEIGHT, standard.heightCm()));
        minutes = getIntent().getIntExtra(MINUTES, 25);
        Wallet.DeskSession activeDesk = store.current().deskSession;
        if (activeDesk != null) sessionId = activeDesk.id();
        if (state != null) {
            sessionId = state.getLong("deskSessionId", sessionId);
            installRequested = state.getBoolean("installRequested");
            permissionRequested = state.getBoolean("permissionRequested");
        }
        render();
        if (Build.VERSION.SDK_INT >= 33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::requestClose);
    }

    private void render() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BACKGROUND);
        renderer = new DeskArRenderer(() -> runOnUiThread(this::cameraFailed));
        renderer.setSize(zoneSize);
        preview = new GLSurfaceView(this);
        preview.setEGLContextClientVersion(2);
        preview.setPreserveEGLContextOnPause(true);
        preview.setRenderer(renderer);
        preview.setRenderMode(GLSurfaceView.RENDERMODE_WHEN_DIRTY);
        preview.setOnTouchListener((view, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                if (cameraRunning && sessionId == 0) {
                    deskRest.reset(SystemClock.elapsedRealtime());
                    insideSince = 0;
                    renderer.tap(event.getX(), event.getY());
                }
                view.performClick();
            }
            return true;
        });
        root.addView(preview, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout panel = Ui.column(this);
        Ui.pad(panel, 16, 12, 16, 12);
        panel.setBackground(Ui.background(this, 0xF21D221C, 18));
        panel.addView(Ui.eyebrow(this, "DESK FOCUS  /  " + minutes + " MIN", Ui.LIME));
        Ui.gap(panel, 4);
        title = Ui.text(this, "", 24, Ui.INK, true);
        details = Ui.text(this, "", 15, Ui.MUTED, false);
        panel.addView(title);
        Ui.gap(panel, 4);
        panel.addView(details);
        Ui.gap(panel, 8);
        resize = Ui.button(this, "", false, this::resizeZone);
        LinearLayout.LayoutParams resizeLayout = new LinearLayout.LayoutParams(-1, -2);
        resizeLayout.bottomMargin = Ui.dp(this, 8);
        panel.addView(resize, resizeLayout);
        updateResizeButton();
        action = Ui.button(this, "Back to Wallet", false, this::requestClose);
        panel.addView(action);
        FrameLayout.LayoutParams panelLayout = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        int margin = Ui.dp(this, 16);
        panelLayout.setMargins(margin, 0, margin, margin);
        root.addView(panel, panelLayout);

        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            panel.setOnApplyWindowInsetsListener((view, insets) -> {
                Insets edges = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                FrameLayout.LayoutParams layout = (FrameLayout.LayoutParams) view.getLayoutParams();
                layout.setMargins(margin + edges.left, 0, margin + edges.right, margin + edges.bottom);
                view.setLayoutParams(layout);
                return insets;
            });
        }
        setContentView(root);
    }

    @Override protected void onResume() {
        super.onResume();
        visible = true;
        if (complete) return;
        if (sessionId != 0 && !hasDeskSession()) {
            endDisplay();
        } else if (sessionId != 0 && session == null) {
            show("Desk position lost", "The camera session restarted. End this session to set a new rectangle.",
                    "End session", this::requestClose);
            handler.post(tick);
        } else if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else if (sessionId != 0) {
            show("Camera access is off", "End this session, then enable the camera when setting up Desk Focus again.",
                    "End session", this::requestClose);
            handler.post(tick);
        } else {
            showCameraPermission();
        }
    }

    private void showCameraPermission() {
        boolean openSettings = permissionRequested
                && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA);
        show("Use the camera to place a rectangle",
                "Desk Focus uses the rear camera to find the rectangle, then checks for motion while the phone "
                        + "rests flat. It doesn’t record or send images.",
                openSettings ? "Open camera permissions" : "Enable camera", () -> {
                    if (openSettings) {
                        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", getPackageName(), null)));
                    } else {
                        permissionRequested = true;
                        requestPermissions(new String[] {Manifest.permission.CAMERA}, CAMERA_REQUEST);
                    }
                });
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode != CAMERA_REQUEST || !visible) return;
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            showCameraPermission();
        }
    }

    private void startCamera() {
        if (cameraRunning) return;
        try {
            if (session == null) {
                if (ArCoreApk.getInstance().requestInstall(this, !installRequested)
                        == ArCoreApk.InstallStatus.INSTALL_REQUESTED) {
                    installRequested = true;
                    show("Setting up AR", "Follow Android’s prompt to install or update Google Play Services for AR.",
                            "Back to Wallet", this::requestClose);
                    return;
                }
                session = new Session(this);
                Config config = session.getConfig();
                config.setPlaneFindingMode(Config.PlaneFindingMode.HORIZONTAL);
                config.setLightEstimationMode(Config.LightEstimationMode.DISABLED);
                session.configure(config);
            }
            session.resume();
        } catch (UnavailableException | CameraNotAvailableException | SecurityException | FatalException error) {
            Log.w("DeskFocus", "Could not start AR tracking", error);
            show("Desk Focus is unavailable",
                    sessionId == 0 ? "Check camera access and Google Play Services for AR. You can still use the regular focus timer."
                            : "End this session, then check camera access before starting Desk Focus again.",
                    sessionId == 0 ? "Back to Wallet" : "End session", this::requestClose);
            if (sessionId != 0) handler.post(tick);
            return;
        }
        cameraRunning = true;
        if (sessionId == 0) motion.start();
        renderer.setSession(session, getWindowManager().getDefaultDisplay().getRotation());
        preview.onResume();
        preview.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        if (sessionId == 0) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        handler.post(tick);
    }

    private void cameraFailed() {
        if (!cameraRunning) return;
        stopCamera();
        show("Camera stopped", "Return to Wallet and try Desk Focus again.",
                sessionId == 0 ? "Back to Wallet" : "End session", this::requestClose);
        if (sessionId != 0) handler.post(tick);
    }

    private void refreshDesk() {
        handler.removeCallbacks(tick);
        if (!visible || complete) return;
        if (sessionId != 0 && !hasDeskSession()) {
            endDisplay();
            return;
        }
        if (sessionId != 0) {
            if (cameraRunning) DeskFocusAlarmService.report(sessionId, renderer.reading());
            showActiveSession();
        } else if (cameraRunning) {
            updatePlacement();
        }
        if (cameraRunning || sessionId != 0) handler.postDelayed(tick, 120);
    }

    private void showActiveSession() {
        DeskZone.Reading reading = DeskFocusAlarmService.position(sessionId);
        if (reading == null) return;
        Wallet wallet = store.current();
        boolean paused = wallet.deskSession.paused();
        String countdown = formatTime(wallet.focusRemaining(store.clock()));
        String description = switch (reading.position()) {
                case INSIDE -> {
                    if (paused) yield "Phone inside the rectangle. Resuming…";
                    yield DeskFocusAlarmService.usingMotion(sessionId)
                            ? "Phone resting flat. Movement detection keeps working with the screen off."
                            : "Phone inside the rectangle. You can turn the screen off once it’s resting flat.";
                }
                case OUTSIDE, NEAR_DESK, MOVED -> "Show the rectangle to the camera, then set the phone down inside it.";
                default -> "Show the rectangle area to the rear camera, then set the phone down again.";
        };
        show(paused ? "Paused · " + countdown : countdown, description, "End session", this::requestClose);
    }

    private void updatePlacement() {
        if (resizing) return;
        long now = SystemClock.elapsedRealtime();
        DeskZone.Reading reading = deskRest.resolve(renderer.reading(), motion.reading(), now);
        DeskZone.Position position = reading.position();
        if (position != DeskZone.Position.INSIDE) insideSince = 0;
        switch (position) {
            case SCANNING -> show("Scan a desk", "Move the camera slowly around a well-lit, textured surface.",
                    "Back to Wallet", this::requestClose);
            case READY_TO_PLACE -> show("Tap a flat surface",
                    "Tap where you want the center of the rectangle.", "Back to Wallet", this::requestClose);
            case OUTSIDE, NEAR_DESK -> show("Put your phone in the rectangle",
                    "Lower it screen-up inside the rectangle. The timer starts when the phone stays in place.",
                    "Back to Wallet", this::requestClose);
            case TRACKING_LOST, MOVED -> show("Find the rectangle again",
                    "Point the rear camera back toward the surface you scanned.", "Back to Wallet", this::requestClose);
            case INSIDE -> {
                if (insideSince == 0) insideSince = reading.time();
                show("Hold position", "Desk Focus starts automatically when the phone stays in place.",
                        "Back to Wallet", this::requestClose);
                if (reading.time() - insideSince >= DeskZone.PLACEMENT_TIME) beginFocus(reading);
            }
        }
    }

    private void resizeZone() {
        if (sessionId != 0 || resizing) return;
        resizing = true;
        insideSince = 0;
        DeskSizeDialog.show(this, zoneSize, size -> {
            zoneSize = size;
            renderer.setSize(size);
            deskRest.reset(SystemClock.elapsedRealtime());
            getPreferences(MODE_PRIVATE).edit().putInt(WIDTH, size.widthCm())
                    .putInt(DEPTH, size.depthCm()).putInt(HEIGHT, size.heightCm()).apply();
            updateResizeButton();
        }, () -> {
            insideSince = 0;
            resizing = false;
        });
    }

    private void updateResizeButton() {
        resize.setVisibility(sessionId == 0 ? View.VISIBLE : View.GONE);
        resize.setText(getString(R.string.desk_zone_resize_dimensions, zoneSize.widthCm(),
                zoneSize.depthCm(), zoneSize.heightCm()));
    }

    private void beginFocus(DeskZone.Reading reading) {
        if (!store.change((wallet, clock) -> wallet.startDeskFocus(minutes, clock))) {
            toast("Could not start Desk Focus.");
            finish();
            return;
        }
        sessionId = store.current().deskSession.id();
        renderer.lockZone();
        updateResizeButton();
        try {
            DeskFocusAlarmService.report(sessionId, renderer.reading());
            DeskFocusAlarmService.start(this, sessionId, reading.time());
            motion.stop();
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } catch (IllegalStateException | SecurityException error) {
            Log.w("DeskFocus", "Could not start movement alert", error);
            store.change((wallet, clock) -> wallet.cancelFocus());
            toast("Could not start the movement alert.");
            finish();
        }
    }

    private boolean hasDeskSession() {
        return store.current().matchesDeskSession(sessionId);
    }

    private void requestClose() {
        if (!hasDeskSession()) {
            finish();
            return;
        }
        new AlertDialog.Builder(this).setTitle("End Desk Focus?")
                .setMessage("The movement alert stops. You’ll keep the credits from any completed minutes.")
                .setNegativeButton("Keep focusing", null)
                .setPositiveButton("End session", (dialog, button) -> {
                    store.change((wallet, clock) -> wallet.matchesDeskSession(sessionId) && wallet.cancelFocus());
                    DeskFocusAlarmService.stop(this, sessionId);
                    finish();
                }).show();
    }

    private void endDisplay() {
        complete = true;
        stopCamera();
        DeskFocusAlarmService.stop(this, sessionId);
        show("Desk Focus ended", "Check your balance in Wallet.", "Back to Wallet", this::finish);
    }

    private void show(String headline, String message, String label, Runnable click) {
        if (!headline.contentEquals(title.getText())) title.setText(headline);
        if (!message.contentEquals(details.getText())) details.setText(message);
        if (!label.contentEquals(action.getText())) action.setText(label);
        action.setOnClickListener(view -> click.run());
    }

    private void stopCamera() {
        if (!cameraRunning) return;
        motion.stop();
        deskRest.reset(SystemClock.elapsedRealtime());
        if (sessionId != 0) DeskFocusAlarmService.report(sessionId,
                new DeskZone.Reading(DeskZone.Position.TRACKING_LOST, SystemClock.elapsedRealtime()));
        preview.onPause();
        session.pause();
        renderer.setSession(null, 0);
        cameraRunning = false;
        insideSince = 0;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    @Override protected void onPause() {
        visible = false;
        handler.removeCallbacks(tick);
        stopCamera();
        super.onPause();
    }

    @Override protected void onDestroy() {
        if (session != null) session.close();
        super.onDestroy();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putLong("deskSessionId", sessionId);
        state.putBoolean("installRequested", installRequested);
        state.putBoolean("permissionRequested", permissionRequested);
    }

    // On Android 13 and later, the dispatcher registered in onCreate handles Back.
    @SuppressLint("GestureBackNavigation")
    @Override public void onBackPressed() {
        requestClose();
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private static String formatTime(long remaining) {
        long seconds = (remaining + 999) / 1000;
        return String.format(Locale.getDefault(), "%02d:%02d", seconds / 60, seconds % 60);
    }
}
