package app.focuswallet;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.window.OnBackInvokedDispatcher;

public final class BlockScreenActivity extends Activity {
    private static final String APP_PACKAGE = "blocked_package";

    static Intent show(Context context, String packageName) {
        return new Intent(context, BlockScreenActivity.class).putExtra(APP_PACKAGE, packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (Build.VERSION.SDK_INT >= 33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::goHome);
    }

    @Override protected void onResume() {
        super.onResume();
        render();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        render();
    }

    private void render() {
        String blockedPackage = getIntent().getStringExtra(APP_PACKAGE);
        WalletStore store = WalletStore.get(this);
        if (!AppBlockerService.isConnected() || !store.blocked().contains(blockedPackage)
                || store.unlockRemaining() > 0) {
            finish();
            return;
        }

        ScrollView cover = new ScrollView(this);
        cover.setFillViewport(true);
        cover.setBackgroundColor(Ui.BACKGROUND);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            cover.setOnApplyWindowInsetsListener((view, insets) -> {
                Insets edges = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                view.setPadding(edges.left, edges.top, edges.right, edges.bottom);
                return insets;
            });
        }
        LinearLayout panel = Ui.column(this);
        panel.setGravity(Gravity.CENTER);
        Ui.pad(panel, 24, 24, 24, 24);
        cover.addView(panel);

        TextView mark = Ui.eyebrow(this, "FOCUS WALLET  /  APP LOCKED", Ui.LIME);
        mark.setGravity(Gravity.CENTER);
        panel.addView(mark);
        Ui.gap(panel, 14);
        TextView title = Ui.text(this, appLabel(blockedPackage) + " is locked", 32, Ui.INK, true);
        title.setGravity(Gravity.CENTER);
        if (Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        panel.addView(title);
        Ui.gap(panel, 10);
        TextView message = Ui.text(this, "Earn credits by focusing, then spend them to open your locked apps.",
                16, Ui.MUTED, false);
        message.setGravity(Gravity.CENTER);
        panel.addView(message);
        Ui.gap(panel, 24);
        panel.addView(Ui.button(this, "Open Focus Wallet", true, this::openWallet));
        Ui.gap(panel, 8);
        panel.addView(Ui.button(this, "Go to Home screen", false, this::goHome));
        setContentView(cover);
        cover.requestApplyInsets();
    }

    private String appLabel(String packageName) {
        PackageManager manager = getPackageManager();
        try {
            return manager.getApplicationInfo(packageName, 0).loadLabel(manager).toString();
        } catch (PackageManager.NameNotFoundException ignored) {
            return packageName;
        }
    }

    private void openWallet() {
        Intent intent = DeskFocusAlarmService.active() ? DeskFocusActivity.resumeIntent(this)
                : new Intent(this, MainActivity.class);
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
    }

    private void goHome() {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        startActivity(home);
        finish();
    }

    // On Android 13 and later, the dispatcher registered in onCreate handles Back.
    @SuppressLint("GestureBackNavigation")
    @Override public void onBackPressed() {
        goHome();
    }
}
