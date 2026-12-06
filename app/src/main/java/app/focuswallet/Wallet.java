package app.focuswallet;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

final class Wallet {
    static final long MINUTE = 60_000L;

    record Clock(long elapsed, long wall, int boot) {
        String day() {
            LocalDate date = Instant.ofEpochMilli(wall).atZone(ZoneId.systemDefault()).toLocalDate();
            return date.toString();
        }
    }

    enum Kind { FOCUS, WITHDRAWAL, REFUND }

    record Entry(Kind kind, int credits, int minutes, long date, String spendingDay) {}

    record Timer(long deadline, int boot, int minutes, int rate, String spendingDay) {
        static Timer start(Clock clock, int minutes, int rate) {
            return new Timer(clock.elapsed() + minutes * MINUTE, clock.boot(), minutes, rate, clock.day());
        }

        long remaining(Clock clock) {
            return boot == clock.boot() ? Math.max(0, deadline - clock.elapsed()) : 0;
        }
    }

    final List<Entry> history;
    Timer focus;
    Timer unlock;
    int rate = 1;
    int dailyLimit;

    Wallet() {
        history = new ArrayList<>();
    }

    Wallet(Wallet source) {
        history = new ArrayList<>(source.history);
        focus = source.focus;
        unlock = source.unlock;
        rate = source.rate;
        dailyLimit = source.dailyLimit;
    }

    int balance() {
        int balance = 0;
        for (Entry entry : history) {
            balance += entry.credits();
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
        int affordable = balance() / rate;
        return dailyLimit == 0 ? affordable : Math.min(affordable,
                Math.max(0, dailyLimit - spentToday(clock)));
    }

    boolean settle(Clock clock) {
        boolean changed = false;
        if (focus != null && focus.remaining(clock) == 0) {
            if (focus.boot() == clock.boot()) {
                long completedAt = clock.wall() - (clock.elapsed() - focus.deadline());
                history.add(new Entry(Kind.FOCUS, focus.minutes(), focus.minutes(), completedAt, ""));
            }
            focus = null;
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

    boolean cancelFocus() {
        if (focus == null) return false;
        focus = null;
        return true;
    }

    boolean withdraw(int minutes, Clock clock) {
        if (minutes < 1 || focus != null || unlock != null || minutes > availableMinutes(clock)) {
            return false;
        }
        unlock = Timer.start(clock, minutes, rate);
        history.add(new Entry(Kind.WITHDRAWAL, -minutes * rate, minutes, clock.wall(), unlock.spendingDay()));
        return true;
    }

    boolean relock(Clock clock) {
        if (unlock == null) return false;
        int unused = (int) (unlock.remaining(clock) / MINUTE);
        if (unused > 0) {
            history.add(new Entry(Kind.REFUND, unused * unlock.rate(), unused, clock.wall(),
                    unlock.spendingDay()));
        }
        unlock = null;
        return true;
    }
}
