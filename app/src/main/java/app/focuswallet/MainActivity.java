package app.focuswallet;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.DateFormat;
import java.text.NumberFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class MainActivity extends Activity {
    private enum Page { WALLET, APPS, HISTORY }

    private static final int[] FOCUS_LENGTHS = {1, 5, 15, 25, 45, 60};
    private static final int[] RATES = {1, 2, 3, 5};
    private static final int[] LIMITS = {0, 15, 30, 45, 60, 90, 120};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::refreshWallet;
    private final Runnable historyTick = this::refreshHistory;
    private WalletStore store;
    private Page page = Page.WALLET;
    private boolean visible;
    private TextView balance;
    private TextView budget;
    private TextView statusTag;
    private TextView timerCaption;
    private TextView timerValue;
    private TextView timerDetail;
    private Button timerAction;
    private Button focusButton;
    private Button unlockButton;
    private BaseAdapter historyAdapter;
    private List<Wallet.Entry> shownHistory;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = WalletStore.get(this);
        if (state != null) page = Page.values()[state.getInt("page")];
    }

    @Override protected void onResume() {
        super.onResume();
        visible = true;
        render();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        page = Page.WALLET;
        if (visible) render();
    }

    @Override protected void onPause() {
        visible = false;
        handler.removeCallbacks(tick);
        handler.removeCallbacks(historyTick);
        super.onPause();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("page", page.ordinal());
    }

    private void render() {
        handler.removeCallbacks(tick);
        handler.removeCallbacks(historyTick);
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BACKGROUND);
        applyInsets(root);
        root.addView(header());

        View content = switch (page) {
            case WALLET -> walletPage();
            case APPS -> AppPicker.create(this, store, this::showPermission,
                    notificationBlockingLabel(), this::showNotificationPermission);
            case HISTORY -> historyPage();
        };
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(navigation());
        setContentView(root);
        root.requestApplyInsets();
        if (page == Page.WALLET) refreshWallet();
        if (page == Page.HISTORY) refreshHistory();
    }

    private void applyInsets(View root) {
        if (Build.VERSION.SDK_INT < 30) return;
        getWindow().setDecorFitsSystemWindows(false);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets padding = insets.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            view.setPadding(padding.left, padding.top, padding.right, padding.bottom);
            return insets;
        });
    }

    private View header() {
        LinearLayout header = Ui.row(this);
        Ui.pad(header, 20, 6, 20, 8);
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_wallet);
        header.addView(icon, Ui.dp(this, 32), Ui.dp(this, 32));
        Ui.gap(header, 10);
        TextView title = Ui.text(this, "Focus Wallet", 19, Ui.INK, true);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        Ui.gap(header, 8);
        header.addView(Ui.button(this, "Settings", false, this::showSettings));
        return header;
    }

    private View navigation() {
        LinearLayout nav = Ui.row(this);
        Ui.pad(nav, 20, 8, 20, 10);
        addTab(nav, Page.WALLET, "Wallet");
        Ui.gap(nav, 8);
        addTab(nav, Page.APPS, "Block list");
        Ui.gap(nav, 8);
        addTab(nav, Page.HISTORY, "Activity");
        return nav;
    }

    private void addTab(LinearLayout nav, Page destination, String label) {
        Button tab = Ui.button(this, label, page == destination, () -> openPage(destination));
        tab.setSelected(page == destination);
        nav.addView(tab, new LinearLayout.LayoutParams(0, -2, 1));
    }

    private void openPage(Page destination) {
        if (page == destination) return;
        View field = getCurrentFocus();
        if (field instanceof EditText) {
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(field.getWindowToken(), 0);
        }
        page = destination;
        render();
    }

    private View walletPage() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        FrameLayout frame = new FrameLayout(this);
        scroll.addView(frame);
        LinearLayout content = Ui.column(this);
        Ui.pad(content, 20, 6, 20, 16);
        frame.addView(content, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        frame.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            int width = Math.min(right - left, Ui.dp(this, 560));
            ViewGroup.LayoutParams params = content.getLayoutParams();
            if (width > 0 && params.width != width) {
                params.width = width;
                content.setLayoutParams(params);
            }
        });

        content.addView(Ui.eyebrow(this, "THE SCREEN TIME WALLET", Ui.LIME));
        Ui.gap(content, 6);
        content.addView(heading("Earn your screen time."));
        Ui.gap(content, 4);
        content.addView(Ui.text(this, "Focus first. Spend credits when you’re ready.", 15, Ui.MUTED, false));
        Ui.gap(content, 16);
        content.addView(creditCard());
        Ui.gap(content, 12);

        LinearLayout actions = Ui.row(this);
        focusButton = Ui.button(this, "Start focus", true, this::showFocus);
        unlockButton = Ui.button(this, "Unlock apps", false, this::showWithdrawal);
        actions.addView(focusButton, new LinearLayout.LayoutParams(0, -2, 1));
        Ui.gap(actions, 8);
        actions.addView(unlockButton, new LinearLayout.LayoutParams(0, -2, 1));
        content.addView(actions);
        Ui.gap(content, 12);
        content.addView(Ui.button(this, getString(R.string.open_focus_zone), false,
                () -> app.focuszone.FocusZone.open(this)));
        Ui.gap(content, 14);

        LinearLayout panel = Ui.column(this);
        Ui.pad(panel, 16, 13, 16, 13);
        panel.setBackground(Ui.outline(this, Ui.SURFACE, 18));
        timerCaption = Ui.eyebrow(this, "", Ui.LIME);
        timerValue = Ui.text(this, "", 25, Ui.INK, true);
        timerDetail = Ui.text(this, "", 14, Ui.MUTED, false);
        timerAction = Ui.button(this, "", false, this::onStatusAction);
        panel.addView(timerCaption);
        Ui.gap(panel, 5);
        panel.addView(timerValue);
        Ui.gap(panel, 3);
        panel.addView(timerDetail);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(-1, -2);
        actionParams.topMargin = Ui.dp(this, 10);
        panel.addView(timerAction, actionParams);
        content.addView(panel);
        return scroll;
    }

    private View creditCard() {
        LinearLayout card = Ui.column(this);
        Ui.pad(card, 18, 15, 18, 15);
        GradientDrawable gradient = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] {0xFFEBFFAA, Ui.LIME, 0xFFA9D549});
        gradient.setCornerRadius(Ui.dp(this, 22));
        card.setBackground(gradient);
        LinearLayout cardTop = Ui.row(this);
        cardTop.addView(Ui.eyebrow(this, "FOCUS CARD", Ui.DARK),
                new LinearLayout.LayoutParams(0, -2, 1));
        statusTag = Ui.eyebrow(this, "", Ui.DARK);
        Ui.pad(statusTag, 8, 4, 8, 4);
        statusTag.setBackground(Ui.background(this, 0x330D3611, 9));
        cardTop.addView(statusTag);
        card.addView(cardTop);
        Ui.gap(card, 3);
        LinearLayout creditRow = Ui.row(this);
        balance = Ui.text(this, "", 50, Ui.DARK, true);
        balance.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
        creditRow.addView(balance, new LinearLayout.LayoutParams(0, -2, 1));
        creditRow.addView(Ui.eyebrow(this, "CREDITS", Ui.DARK));
        card.addView(creditRow);
        View line = new View(this);
        line.setBackgroundColor(0x441D290C);
        card.addView(line, -1, Ui.dp(this, 1));
        Ui.gap(card, 8);
        budget = Ui.text(this, "", 14, Ui.DARK, true);
        card.addView(budget);
        return card;
    }

    private void refreshWallet() {
        handler.removeCallbacks(tick);
        if (!visible || page != Page.WALLET) return;
        Wallet wallet = store.current();
        Wallet.Clock clock = store.clock();
        boolean connected = AppBlockerService.isConnected();
        boolean hasApps = !store.blocked().isEmpty();
        balance.setText(formatCredits(wallet.balanceUnits()));
        budget.setText("Unlock budget  ·  " + minutes(wallet.availableMinutes(clock)));
        statusTag.setText(wallet.unlock != null ? "UNLOCKED" : connected && hasApps ? "LOCKED" : "NO BLOCK");
        focusButton.setEnabled(wallet.focus == null && wallet.unlock == null);
        unlockButton.setEnabled(wallet.focus == null && wallet.unlock == null);
        focusButton.setAlpha(focusButton.isEnabled() ? 1f : 0.45f);
        unlockButton.setAlpha(unlockButton.isEnabled() ? 1f : 0.45f);
        timerAction.setVisibility(View.VISIBLE);

        if (wallet.focus != null) {
            String remaining = countdown(wallet.focusRemaining(clock));
            if (wallet.deskSession == null) {
                timerCaption.setText("FOCUS SESSION");
                timerValue.setText(remaining);
                timerDetail.setText("Earn " + credits(Wallet.FOCUS_UNITS_PER_MINUTE)
                        + " per completed minute, even with the screen off.");
            } else {
                timerCaption.setText("DESK FOCUS");
                if (!DeskFocusAlarmService.active()) {
                    timerValue.setText("Tracking stopped");
                    timerDetail.setText("End the session to set up a new rectangle.");
                } else {
                    timerValue.setText(wallet.deskSession.paused() ? "Paused · " + remaining : remaining);
                    timerDetail.setText("Time counts only while your phone is inside the rectangle.");
                }
            }
            timerAction.setText("End session");
        } else if (wallet.unlock != null) {
            timerCaption.setText("UNLOCK ACTIVE");
            timerValue.setText(countdown(wallet.unlock.remaining(clock)));
            timerDetail.setText("Your selected apps re-lock when time is up. Lock now to refund whole unused minutes.");
            timerAction.setText("Lock now");
        } else if (!connected) {
            timerCaption.setText("SETUP");
            timerValue.setText("Enable app blocking");
            timerDetail.setText("Allow Focus Wallet to detect the foreground app and take you to the lock screen.");
            timerAction.setText("Set up blocking");
        } else if (!hasApps) {
            timerCaption.setText("SETUP");
            timerValue.setText("Choose apps to lock");
            timerDetail.setText("Pick the apps you want to unlock with credits.");
            timerAction.setText("Choose apps");
        } else {
            timerCaption.setText("READY TO FOCUS");
            timerValue.setText("Your apps are locked");
            timerDetail.setText("Earn " + credits(Wallet.FOCUS_UNITS_PER_MINUTE)
                    + " per completed focus minute. Unlock minutes cost "
                    + credits(Wallet.units(wallet.rate)) + " each.");
            timerAction.setVisibility(View.GONE);
        }
        handler.postDelayed(tick, 500);
    }

    private void onStatusAction() {
        Wallet wallet = store.current();
        if (wallet.focus != null) {
            new AlertDialog.Builder(this).setTitle("End focus early?")
                    .setMessage("You’ll keep the credits from any completed minutes.")
                    .setNegativeButton("Keep focusing", null)
                    .setPositiveButton("End session", (dialog, choice) -> {
                        store.change((current, clock) -> current.cancelFocus());
                        refreshWallet();
                    }).show();
        } else if (wallet.unlock != null) {
            store.change(Wallet::relock);
            refreshWallet();
        } else if (!AppBlockerService.isConnected()) {
            showPermission();
        } else {
            openPage(Page.APPS);
        }
    }

    private void showFocus() {
        new AlertDialog.Builder(this).setTitle("Start focus")
                .setItems(new String[] {"Desk Focus · camera and movement alert", "Timer only · camera off"},
                        (dialog, choice) -> chooseFocusLength(choice == 0))
                .setNegativeButton("Cancel", null).show();
    }

    private void chooseFocusLength(boolean deskFocus) {
        choose(deskFocus ? "Desk Focus duration" : "Focus session", FOCUS_LENGTHS, 25, MainActivity::minutes, duration -> {
            if (deskFocus) {
                startActivity(DeskFocusActivity.createIntent(this, duration));
                return;
            }
            if (!store.change((wallet, clock) -> wallet.startFocus(duration, clock))) {
                toast("Could not start a focus session.");
            }
            refreshWallet();
        }, deskFocus ? "Set up rectangle" : "Start focus");
    }

    private void showWithdrawal() {
        if (!AppBlockerService.isConnected()) {
            showPermission();
            return;
        }
        if (store.blocked().isEmpty()) {
            toast("Select apps to lock first.");
            openPage(Page.APPS);
            return;
        }
        Wallet wallet = store.current();
        int max = wallet.availableMinutes(store.clock());
        if (max == 0) {
            toast(wallet.balanceUnits() < Wallet.units(wallet.rate)
                    ? "Complete a focus session to earn credits." : "Your daily unlock limit has been reached.");
            return;
        }

        LinearLayout content = Ui.column(this);
        Ui.pad(content, 24, 8, 24, 4);
        String durationHint = max == 1 ? "1 minute" : "1–" + max + " minutes";
        content.addView(Ui.text(this, "Unlock all selected apps for " + durationHint + ".", 15, Ui.MUTED, false));
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setSingleLine(true);
        input.setHint("Minutes");
        input.setFilters(new InputFilter[] {new InputFilter.LengthFilter(String.valueOf(max).length())});
        input.setText(String.valueOf(Math.min(5, max)));
        input.selectAll();
        content.addView(input);
        TextView cost = Ui.text(this, "", 15, Ui.LIME, true);
        content.addView(cost);

        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Unlock apps").setView(content)
                .setNegativeButton("Cancel", null).setPositiveButton("Spend credits", null).create();
        dialog.setOnShowListener(ignored -> {
            Button spend = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            Runnable showCost = () -> {
                int duration = number(input);
                boolean valid = duration >= 1 && duration <= max;
                spend.setEnabled(valid);
                cost.setText(valid ? "Cost: " + credits(Wallet.units(duration * wallet.rate)) : "Enter " + durationHint);
            };
            input.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                    showCost.run();
                }
                @Override public void afterTextChanged(Editable value) {}
            });
            spend.setOnClickListener(view -> {
                if (!AppBlockerService.isConnected() || store.blocked().isEmpty()) {
                    toast("Enable blocking and select apps before unlocking.");
                    return;
                }
                if (store.change((current, clock) -> current.withdraw(number(input), clock))) {
                    dialog.dismiss();
                    refreshWallet();
                } else {
                    toast("Could not unlock apps. Check your current budget.");
                }
            });
            showCost.run();
        });
        input.requestFocus();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        dialog.show();
    }

    private void showSettings() {
        Wallet wallet = store.current();
        String limit = wallet.dailyLimit == 0 ? "Off" : minutes(wallet.dailyLimit);
        new AlertDialog.Builder(this).setTitle("Wallet settings").setItems(new String[] {
                "Exchange rate  ·  " + credits(Wallet.units(wallet.rate)) + " per unlock minute",
                "Daily spending limit  ·  " + limit,
                "App blocking & privacy",
                notificationBlockingLabel()
        }, (dialog, selection) -> {
            switch (selection) {
                case 0 -> choose("Exchange rate", RATES, wallet.rate,
                        value -> credits(Wallet.units(value)) + " per unlock minute",
                        value -> store.change((current, clock) -> {
                            current.rate = value;
                            return true;
                        }), "Save");
                case 1 -> choose("Daily spending limit", LIMITS, wallet.dailyLimit,
                        value -> value == 0 ? "No limit" : minutes(value) + " per day",
                        value -> store.change((current, clock) -> {
                            current.dailyLimit = value;
                            return true;
                        }), "Save");
                case 2 -> showPermission();
                case 3 -> showNotificationPermission();
            }
        }).setNegativeButton("Close", null).show();
    }

    private interface OptionLabel { String label(int value); }
    private interface OptionAction { void apply(int value); }

    private void choose(String title, int[] options, int current, OptionLabel format, OptionAction apply,
                        String confirm) {
        String[] labels = new String[options.length];
        int[] picked = {0};
        for (int i = 0; i < options.length; i++) {
            labels[i] = format.label(options[i]);
            if (options[i] == current) picked[0] = i;
        }
        new AlertDialog.Builder(this).setTitle(title)
                .setSingleChoiceItems(labels, picked[0], (dialog, choice) -> picked[0] = choice)
                .setNegativeButton("Cancel", null).setPositiveButton(confirm, (dialog, choice) -> {
                    apply.apply(options[picked[0]]);
                    refreshWallet();
                }).show();
    }

    private void showPermission() {
        boolean connected = AppBlockerService.isConnected();
        new AlertDialog.Builder(this).setTitle("App blocking & privacy")
                .setMessage("Focus Wallet uses Android’s Accessibility Service to detect which app is in "
                        + "the foreground and take you to the lock screen when an app you selected is locked. It does not read "
                        + "screen content or keep app usage logs. Your block list and wallet stay on this "
                        + "device. App blocking is optional and you can turn it off in Android Settings.")
                .setNegativeButton(connected ? "Close" : "Not now", null)
                .setPositiveButton(connected ? "Open Settings" : "Agree & open Settings",
                        (dialog, choice) -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .show();
    }

    private String notificationBlockingLabel() {
        return getString(hasNotificationAccess()
                ? R.string.manage_notification_blocking : R.string.block_notifications);
    }

    private boolean hasNotificationAccess() {
        return Build.VERSION.SDK_INT >= 27 && getSystemService(NotificationManager.class)
                .isNotificationListenerAccessGranted(new ComponentName(this, NotificationBlockerService.class));
    }

    private void showNotificationPermission() {
        new AlertDialog.Builder(this).setTitle(R.string.block_notifications)
                .setMessage(R.string.notification_blocking_disclosure)
                .setNegativeButton("Cancel", null)
                .setPositiveButton(hasNotificationAccess() ? "Open Settings" : "Agree & open Settings",
                        (dialog, choice) -> startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)))
                .show();
    }

    private View historyPage() {
        LinearLayout content = Ui.column(this);
        Ui.pad(content, 20, 8, 20, 12);
        content.addView(heading("Activity"));
        Ui.gap(content, 6);
        content.addView(Ui.text(this, "Your credited sessions, withdrawals and refunds.", 15, Ui.MUTED, false));
        Ui.gap(content, 12);
        ListView list = new ListView(this);
        content.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView empty = Ui.text(this, "No transactions yet. Complete a focus minute to earn your first credits.",
                16, Ui.INK, false);
        Ui.pad(empty, 16, 14, 16, 14);
        empty.setBackground(Ui.outline(this, Ui.SURFACE, 16));
        content.addView(empty);
        list.setEmptyView(empty);

        shownHistory = store.current().history;
        DateFormat dates = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT);
        historyAdapter = new BaseAdapter() {
            @Override public int getCount() { return shownHistory.size(); }
            @Override public Wallet.Entry getItem(int position) {
                return shownHistory.get(shownHistory.size() - 1 - position);
            }
            @Override public long getItemId(int position) { return position; }

            @Override public View getView(int position, View recycled, ViewGroup parent) {
                LinearLayout row;
                if (recycled instanceof LinearLayout) {
                    row = (LinearLayout) recycled;
                } else {
                    row = Ui.row(MainActivity.this);
                    Ui.pad(row, 4, 12, 4, 12);
                    LinearLayout info = Ui.column(MainActivity.this);
                    info.addView(Ui.text(MainActivity.this, "", 16, Ui.INK, true));
                    info.addView(Ui.text(MainActivity.this, "", 13, Ui.MUTED, false));
                    row.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
                    row.addView(Ui.text(MainActivity.this, "", 15, Ui.LIME, true));
                }
                Wallet.Entry entry = getItem(position);
                String label = switch (entry.kind()) {
                    case FOCUS -> "Focus credits";
                    case WITHDRAWAL -> "Apps unlocked";
                    case REFUND -> "Early re-lock refund";
                };
                LinearLayout info = (LinearLayout) row.getChildAt(0);
                ((TextView) info.getChildAt(0)).setText(label);
                ((TextView) info.getChildAt(1)).setText(
                        minutes(entry.minutes()) + "  ·  " + dates.format(new Date(entry.date())));
                TextView amount = (TextView) row.getChildAt(1);
                amount.setTextColor(entry.creditUnits() > 0 ? Ui.LIME : Ui.INK);
                amount.setText((entry.creditUnits() > 0 ? "+" : "−") + credits(Math.abs(entry.creditUnits())));
                return row;
            }
        };
        list.setAdapter(historyAdapter);
        return content;
    }

    private void refreshHistory() {
        if (!visible || page != Page.HISTORY) return;
        Wallet wallet = store.current();
        if (!wallet.history.equals(shownHistory)) {
            shownHistory = wallet.history;
            historyAdapter.notifyDataSetChanged();
        }
        if (wallet.focus != null) handler.postDelayed(historyTick, 1000);
    }

    private TextView heading(String label) {
        TextView text = Ui.text(this, label, 30, Ui.INK, true);
        if (Build.VERSION.SDK_INT >= 28) text.setAccessibilityHeading(true);
        return text;
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private static int number(EditText field) {
        try {
            return Integer.parseInt(field.getText().toString());
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private static String countdown(long remaining) {
        long seconds = (remaining + 999) / 1000;
        return String.format(Locale.getDefault(), "%02d:%02d", seconds / 60, seconds % 60);
    }

    private static String minutes(int value) {
        return value + (value == 1 ? " minute" : " minutes");
    }

    private static String formatCredits(int units) {
        return NumberFormat.getNumberInstance().format((double) units / Wallet.UNITS_PER_CREDIT);
    }

    private static String credits(int units) {
        return formatCredits(units) + (units == Wallet.UNITS_PER_CREDIT ? " credit" : " credits");
    }
}
