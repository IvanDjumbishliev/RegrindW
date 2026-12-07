package app.focuswallet;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** Owns the wallet snapshot. The activity and services access it on the main thread. */
final class WalletStore {
    private static final String STATE = "wallet";
    private static final String BLOCKED = "blocked_apps";
    private static WalletStore instance;

    private final Application application;
    private final SharedPreferences preferences;
    private final int boot;
    private Wallet wallet;
    private Set<String> blocked;

    static WalletStore get(Context context) {
        if (instance == null) instance = new WalletStore((Application) context.getApplicationContext());
        return instance;
    }

    private WalletStore(Application application) {
        this.application = application;
        boot = Settings.Global.getInt(application.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
        preferences = application.getSharedPreferences("focus_wallet", Context.MODE_PRIVATE);
        blocked = Collections.unmodifiableSet(new HashSet<>(
                preferences.getStringSet(BLOCKED, Collections.emptySet())));
        try {
            wallet = decode(new JSONObject(preferences.getString(STATE, "{}")));
        } catch (JSONException | IllegalArgumentException e) {
            Log.e("FocusWallet", "Could not read the wallet", e);
            wallet = new Wallet();
        }
    }

    Wallet.Clock clock() {
        return new Wallet.Clock(SystemClock.elapsedRealtime(), System.currentTimeMillis(), boot);
    }

    long unlockRemaining() {
        return wallet.unlock == null ? 0 : wallet.unlock.remaining(clock());
    }

    Wallet current() {
        Wallet.Clock clock = clock();
        if (wallet.needsSettlement(clock)) {
            Wallet updated = new Wallet(wallet);
            updated.settle(clock);
            if (save(updated)) return wallet;
            return updated;
        }
        return wallet;
    }

    interface Change {
        boolean apply(Wallet wallet, Wallet.Clock clock);
    }

    boolean change(Change change) {
        Wallet updated = new Wallet(wallet);
        Wallet.Clock clock = clock();
        boolean settled = updated.settle(clock);
        if (!change.apply(updated, clock)) {
            if (settled) save(updated);
            return false;
        }
        return save(updated);
    }

    Set<String> blocked() {
        return blocked;
    }

    boolean setBlocked(Set<String> packages) {
        Set<String> copy = new HashSet<>(packages);
        if (!preferences.edit().putStringSet(BLOCKED, copy).commit()) {
            reportWriteFailure();
            return false;
        }
        blocked = Collections.unmodifiableSet(copy);
        return true;
    }

    void addListener(SharedPreferences.OnSharedPreferenceChangeListener listener) {
        preferences.registerOnSharedPreferenceChangeListener(listener);
    }

    void removeListener(SharedPreferences.OnSharedPreferenceChangeListener listener) {
        preferences.unregisterOnSharedPreferenceChangeListener(listener);
    }

    private boolean save(Wallet updated) {
        try {
            if (preferences.edit().putString(STATE, encode(updated).toString()).commit()) {
                wallet = updated;
                return true;
            }
        } catch (JSONException e) {
            Log.e("FocusWallet", "Could not encode the wallet", e);
        }
        reportWriteFailure();
        return false;
    }

    private void reportWriteFailure() {
        Toast.makeText(application, "Could not save your wallet. Check device storage.",
                Toast.LENGTH_SHORT).show();
    }

    private static JSONObject encode(Wallet wallet) throws JSONException {
        JSONObject data = new JSONObject().put("rate", wallet.rate).put("dailyLimit", wallet.dailyLimit);
        data.put("focus", encodeTimer(wallet.focus));
        if (wallet.focus != null) data.put("creditedFocusMinutes", wallet.creditedFocusMinutes);
        if (wallet.deskSession != null) {
            data.put("deskSession", new JSONObject().put("id", wallet.deskSession.id())
                    .put("pausedAt", wallet.deskSession.pausedAt()));
        }
        data.put("unlock", encodeTimer(wallet.unlock));
        JSONArray history = new JSONArray();
        for (Wallet.Entry entry : wallet.history) {
            history.put(new JSONObject().put("kind", entry.kind().name()).put("creditUnits", entry.creditUnits())
                    .put("minutes", entry.minutes()).put("date", entry.date())
                    .put("spendingDay", entry.spendingDay()));
        }
        return data.put("history", history);
    }

    private static JSONObject encodeTimer(Wallet.Timer timer) throws JSONException {
        if (timer == null) return null;
        return new JSONObject().put("deadline", timer.deadline()).put("boot", timer.boot())
                .put("minutes", timer.minutes()).put("rate", timer.rate()).put("spendingDay", timer.spendingDay());
    }

    private static Wallet decode(JSONObject data) throws JSONException {
        Wallet wallet = new Wallet();
        wallet.rate = data.optInt("rate", 1);
        wallet.dailyLimit = data.optInt("dailyLimit");
        wallet.focus = decodeTimer(data.optJSONObject("focus"));
        if (wallet.focus != null) wallet.creditedFocusMinutes = data.optInt("creditedFocusMinutes");
        JSONObject desk = data.optJSONObject("deskSession");
        if (wallet.focus != null && desk != null) {
            wallet.deskSession = new Wallet.DeskSession(desk.getLong("id"), desk.getLong("pausedAt"));
        }
        wallet.unlock = decodeTimer(data.optJSONObject("unlock"));
        JSONArray history = data.optJSONArray("history");
        if (history != null) {
            for (int i = 0; i < history.length(); i++) {
                JSONObject entry = history.getJSONObject(i);
                int creditUnits = entry.has("creditUnits") ? entry.getInt("creditUnits")
                        : Wallet.units(entry.getInt("credits"));
                wallet.history.add(new Wallet.Entry(Wallet.Kind.valueOf(entry.getString("kind")),
                        creditUnits, entry.getInt("minutes"), entry.getLong("date"),
                        entry.getString("spendingDay")));
            }
        }
        return wallet;
    }

    private static Wallet.Timer decodeTimer(JSONObject data) throws JSONException {
        if (data == null) return null;
        return new Wallet.Timer(data.getLong("deadline"), data.getInt("boot"), data.getInt("minutes"),
                data.getInt("rate"), data.getString("spendingDay"));
    }
}
