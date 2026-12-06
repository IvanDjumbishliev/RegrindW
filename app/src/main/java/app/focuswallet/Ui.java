package app.focuswallet;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
    static final int BACKGROUND = Color.rgb(17, 20, 17);
    static final int SURFACE = Color.rgb(29, 34, 28);
    static final int LINE = Color.rgb(53, 61, 50);
    static final int INK = Color.rgb(244, 247, 235);
    static final int MUTED = Color.rgb(179, 189, 171);
    static final int LIME = Color.rgb(218, 252, 105);
    static final int DARK = Color.rgb(29, 41, 12);

    static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static LinearLayout column(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    static LinearLayout row(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    static TextView text(Context context, CharSequence label, int size, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(label);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return view;
    }

    static TextView eyebrow(Context context, CharSequence label, int color) {
        TextView view = text(context, label, 11, color, true);
        view.setLetterSpacing(0.13f);
        return view;
    }

    static void pad(View view, int left, int top, int right, int bottom) {
        Context context = view.getContext();
        view.setPadding(dp(context, left), dp(context, top), dp(context, right), dp(context, bottom));
    }

    static void gap(LinearLayout parent, int size) {
        boolean vertical = parent.getOrientation() == LinearLayout.VERTICAL;
        int length = dp(parent.getContext(), size);
        parent.addView(new View(parent.getContext()), vertical ? 1 : length, vertical ? length : 1);
    }

    static GradientDrawable background(Context context, int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(context, radius));
        return shape;
    }

    static GradientDrawable outline(Context context, int color, int radius) {
        GradientDrawable shape = background(context, color, radius);
        shape.setStroke(dp(context, 1), LINE);
        return shape;
    }

    static Button button(Context context, String label, boolean primary, Runnable click) {
        Button button = new Button(context);
        button.setAllCaps(false);
        button.setText(label);
        button.setTextColor(primary ? DARK : INK);
        button.setTextSize(14);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setLetterSpacing(0.01f);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(dp(context, 48));
        button.setMinimumHeight(dp(context, 48));
        button.setStateListAnimator(null);
        button.setElevation(0);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33AAAAAA),
                primary ? background(context, LIME, 14) : outline(context, SURFACE, 14), null));
        pad(button, 10, 8, 10, 8);
        button.setOnClickListener(view -> click.run());
        return button;
    }
}
