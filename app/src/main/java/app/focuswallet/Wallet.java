package app.focuswallet;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

final class Wallet {
    static final long MINUTE = 60_000L;
    static final int UNITS_PER_CREDIT = 2;
    static final int FOCUS_UNITS_PER_MINUTE = 1;

    record Clock(long elapsed, long wall, int boot) {
        String day() {
            LocalDate date = Instant.ofEpochMilli(wall).atZone(ZoneId.systemDefault()).toLocalDate();
            return date.toString();
        }
    }

    enum Kind { FOCUS, WITHDRAWAL, REFUND }

    record Entry(Kind kind, int creditUnits, int minutes, long date, String spendingDay) {}

    record Timer(long deadline, int boot, int minutes, int rate, String spendingDay) {
        static Timer start(Clock clock, int minutes, int rate) {
            return new Timer(clock.elapsed() + minutes * MINUTE, clock.boot(), minutes, rate, clock.day());
        }

        long remaining(Clock clock) {
            return boot == clock.boot() ? Math.max(0, deadline - clock.elapsed()) : 0;
        }
    }

    record DeskSession(long id, long pausedAt) {
        boolean paused() {
            return pausedAt >= 0;
        }
    }

    final List<Entry> history;
    Timer focus;
    int creditedFocusMinutes;
    DeskSession deskSession;
    Timer unlock;
    int rate = 1;
    int dailyLimit;

    Wallet() {
        history = new ArrayList<>();
    }

    Wallet(Wallet source) {
        history = new ArrayList<>(source.history);
        focus = source.focus;
        creditedFocusMinutes = source.creditedFocusMinutes;
        deskSession = source.deskSession;
        unlock = source.unlock;
        rate = source.rate;
        dailyLimit = source.dailyLimit;
    }

    int balanceUnits() {
        int balance = 0;
        for (Entry entry : history) {
            balance += entry.creditUnits();
        }
        return balance;
    }

    int spentToday(Clock clock) {
        String day = clock.day();
        int minutes = 0;
        for (Entry entry : history) {
            if (day.equals(entry.spendingDay())) {
                if (entry.kind() == Kind.WITHDRAWAL) minutes += entry.minutes();
                if (entry.kind() == Kind.REFUND) minutes -= entry.minutes();
            }
        }
        return minutes;
    }

    int availableMinutes(Clock clock) {
        int affordable = balanceUnits() / units(rate);
        return dailyLimit == 0 ? affordable : Math.min(affordable,
                Math.max(0, dailyLimit - spentToday(clock)));
    }

    long focusRemaining(Clock clock) {
        if (focus == null || focus.boot() != clock.boot()) return 0;
        long elapsed = deskSession != null && deskSession.paused() ? deskSession.pausedAt() : clock.elapsed();
        return Math.max(0, focus.deadline() - elapsed);
    }

    private boolean focusNeedsSettlement(Clock clock) {
        return focus != null && (focus.boot() != clock.boot()
                || (deskSession == null && (focus.remaining(clock) == 0 || hasFocusCreditsDue(clock.elapsed()))));
    }

    boolean needsSettlement(Clock clock) {
        return focusNeedsSettlement(clock) || (unlock != null && unlock.remaining(clock) == 0);
    }

    boolean settle(Clock clock) {
        boolean changed = false;
        if (focusNeedsSettlement(clock)) {
            if (focus.boot() != clock.boot()) {
                cancelFocus();
            } else {
                postFocusCredits(clock.elapsed(), clock);
                if (focus.remaining(clock) == 0) cancelFocus();
            }
            changed = true;
        }
        if (unlock != null && unlock.remaining(clock) == 0) {
            unlock = null;
            changed = true;
        }
        return changed;
    }

    boolean startFocus(int minutes, Clock clock) {
        if (minutes < 1 || minutes > 60 || focus != null || unlock != null) return false;
        focus = Timer.start(clock, minutes, 1);
        return true;
    }

    boolean startDeskFocus(int minutes, Clock clock) {
        if (!startFocus(minutes, clock)) return false;
        deskSession = new DeskSession(clock.elapsed() + 1, -1);
        return true;
    }

    boolean matchesDeskSession(long id) {
        return deskSession != null && deskSession.id() == id;
    }

    boolean pauseDeskFocus(long id, long lastInside, Clock clock) {
        if (!matchesDeskSession(id) || deskSession.paused()) return false;
        long start = focus.deadline() - focus.minutes() * MINUTE;
        long pausedAt = Math.max(start, Math.min(lastInside, clock.elapsed()));
        postFocusCredits(pausedAt, clock);
        deskSession = new DeskSession(id, pausedAt);
        return true;
    }

    boolean resumeDeskFocus(long id, Clock clock) {
        if (!matchesDeskSession(id) || !deskSession.paused()) return false;
        long remaining = focusRemaining(clock);
        focus = new Timer(clock.elapsed() + remaining, focus.boot(), focus.minutes(), focus.rate(),
                focus.spendingDay());
        deskSession = new DeskSession(id, -1);
        return true;
    }

    boolean completeDeskFocus(long id, long verifiedInsideAt, Clock clock) {
        if (!matchesDeskSession(id) || deskSession.paused() || focus.boot() != clock.boot()
                || verifiedInsideAt < focus.deadline() || focus.remaining(clock) != 0) return false;
        postFocusCredits(verifiedInsideAt, clock);
        return cancelFocus();
    }

    boolean creditDeskFocus(long id, long verifiedInsideAt, Clock clock) {
        return matchesDeskSession(id) && !deskSession.paused() && focus.boot() == clock.boot()
                && postFocusCredits(verifiedInsideAt, clock);
    }

    boolean hasFocusCreditsDue(long elapsed) {
        return focus != null && focusedMinutesThrough(elapsed) > creditedFocusMinutes;
    }

    private int focusedMinutesThrough(long elapsed) {
        long start = focus.deadline() - focus.minutes() * MINUTE;
        return (int) Math.min(focus.minutes(), Math.max(0, (elapsed - start) / MINUTE));
    }

    private boolean postFocusCredits(long elapsed, Clock clock) {
        int minutes = focusedMinutesThrough(Math.min(elapsed, clock.elapsed()));
        if (minutes <= creditedFocusMinutes) return false;
        long lastMinuteAt = focus.deadline() - (focus.minutes() - minutes) * MINUTE;
        long date = clock.wall() - (clock.elapsed() - lastMinuteAt);
        Entry entry = new Entry(Kind.FOCUS, minutes * FOCUS_UNITS_PER_MINUTE, minutes, date, "");
        // No other transactions can post during focus, so this session's deposit is the last entry.
        if (creditedFocusMinutes == 0) history.add(entry);
        else history.set(history.size() - 1, entry);
        creditedFocusMinutes = minutes;
        return true;
    }

    boolean cancelFocus() {
        if (focus == null) return false;
        focus = null;
        creditedFocusMinutes = 0;
        deskSession = null;
        return true;
    }

    boolean withdraw(int minutes, Clock clock) {
        if (minutes < 1 || focus != null || unlock != null || minutes > availableMinutes(clock)) {
            return false;
        }
        unlock = Timer.start(clock, minutes, rate);
        history.add(new Entry(Kind.WITHDRAWAL, -units(minutes * rate), minutes, clock.wall(),
                unlock.spendingDay()));
        return true;
    }

    boolean relock(Clock clock) {
        if (unlock == null) return false;
        int unused = (int) (unlock.remaining(clock) / MINUTE);
        if (unused > 0) {
            history.add(new Entry(Kind.REFUND, units(unused * unlock.rate()), unused, clock.wall(),
                    unlock.spendingDay()));
        }
        unlock = null;
        return true;
    }

    static int units(int wholeCredits) {
        return wholeCredits * UNITS_PER_CREDIT;
    }
}
