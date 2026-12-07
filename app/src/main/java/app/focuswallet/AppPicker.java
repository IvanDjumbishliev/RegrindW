package app.focuswallet;

import android.content.Context;
import android.content.res.ColorStateList;
import android.os.Build;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

final class AppPicker {
    static View create(Context context, WalletStore store, Runnable setup,
                       String notificationLabel, Runnable notificationSetup) {
        List<LaunchableApps.App> apps = LaunchableApps.list(context);
        LinearLayout content = Ui.column(context);
        Ui.pad(content, 20, 8, 20, 12);
        TextView heading = Ui.text(context, "Block list", 30, Ui.INK, true);
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        content.addView(heading);
        Ui.gap(content, 6);
        content.addView(Ui.text(context, "Selected apps stay locked unless you spend credits to open them. "
                        + "Solve a word puzzle to remove an app.",
                15, Ui.MUTED, false));
        if (!AppBlockerService.isConnected()) {
            Ui.gap(content, 12);
            content.addView(Ui.button(context, "Set up app blocking", true, setup));
        }
        Ui.gap(content, 8);
        content.addView(Ui.button(context, notificationLabel, false, notificationSetup));
        Ui.gap(content, 12);
        TextView count = Ui.eyebrow(context, "", Ui.LIME);
        content.addView(count);
        Ui.gap(content, 8);

        EditText search = new EditText(context);
        search.setSingleLine();
        search.setHint("Search installed apps");
        search.setTextSize(15);
        search.setBackground(Ui.outline(context, Ui.SURFACE, 12));
        Ui.pad(search, 14, 8, 14, 8);
        search.setMinimumHeight(Ui.dp(context, 48));
        content.addView(search);
        Ui.gap(content, 4);

        ListView list = new ListView(context);
        list.setDivider(null);
        content.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView empty = Ui.text(context, "No matching apps.", 15, Ui.MUTED, false);
        Ui.pad(empty, 0, 16, 0, 16);
        content.addView(empty);
        list.setEmptyView(empty);

        List<LaunchableApps.App> matches = new ArrayList<>(apps);
        Runnable showCount = () -> {
            int selected = 0;
            for (LaunchableApps.App app : apps) {
                if (store.blocked().contains(app.packageName())) selected++;
            }
            count.setText(selected + " SELECTED");
        };
        showCount.run();

        BaseAdapter adapter = new BaseAdapter() {
            @Override public int getCount() { return matches.size(); }
            @Override public LaunchableApps.App getItem(int position) { return matches.get(position); }
            @Override public long getItemId(int position) { return position; }

            @Override public View getView(int position, View recycled, ViewGroup parent) {
                LinearLayout row;
                if (recycled instanceof LinearLayout) {
                    row = (LinearLayout) recycled;
                } else {
                    row = Ui.row(context);
                    Ui.pad(row, 6, 4, 6, 4);
                    row.addView(new ImageView(context), Ui.dp(context, 34), Ui.dp(context, 34));
                    CheckBox choice = new CheckBox(context);
                    choice.setTextColor(Ui.INK);
                    choice.setTextSize(16);
                    choice.setMinimumHeight(Ui.dp(context, 48));
                    choice.setPadding(Ui.dp(context, 8), 0, 0, 0);
                    choice.setButtonTintList(new ColorStateList(
                            new int[][] {new int[] {android.R.attr.state_checked}, new int[0]},
                            new int[] {Ui.LIME, Ui.MUTED}));
                    row.addView(choice, new LinearLayout.LayoutParams(0, -2, 1));
                }
                LaunchableApps.App app = getItem(position);
                ImageView icon = (ImageView) row.getChildAt(0);
                icon.setImageDrawable(app.icon(context.getPackageManager()));
                CheckBox choice = (CheckBox) row.getChildAt(1);
                choice.setText(app.label());
                String packageName = app.packageName();
                choice.setChecked(store.blocked().contains(packageName));
                choice.setOnClickListener(view -> {
                    if (store.blocked().contains(packageName)) {
                        choice.setChecked(true);
                        RemovalPuzzle.show(context, app.label(), () -> updateSelection(packageName, false));
                    } else if (!updateSelection(packageName, true)) {
                        choice.setChecked(false);
                    }
                });
                return row;
            }

            private boolean updateSelection(String packageName, boolean blocked) {
                Set<String> selected = new HashSet<>(store.blocked());
                if (blocked) selected.add(packageName);
                else selected.remove(packageName);
                if (!store.setBlocked(selected)) return false;
                showCount.run();
                notifyDataSetChanged();
                return true;
            }
        };
        list.setAdapter(adapter);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                String query = value.toString().trim().toLowerCase(Locale.ROOT);
                matches.clear();
                for (LaunchableApps.App app : apps) {
                    if (app.label().toLowerCase(Locale.ROOT).contains(query)) matches.add(app);
                }
                adapter.notifyDataSetChanged();
            }
            @Override public void afterTextChanged(Editable value) {}
        });
        content.setFocusableInTouchMode(true);
        content.requestFocus();
        return content;
    }
}
