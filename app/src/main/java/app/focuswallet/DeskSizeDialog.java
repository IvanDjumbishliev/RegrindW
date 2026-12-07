package app.focuswallet;

import android.app.AlertDialog;
import android.content.Context;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.function.Consumer;

final class DeskSizeDialog {
    static void show(Context context, DeskZone.Size size, Consumer<DeskZone.Size> apply, Runnable dismissed) {
        ScrollView scroll = new ScrollView(context);
        LinearLayout form = Ui.column(context);
        Ui.pad(form, 24, 8, 24, 4);
        scroll.addView(form);
        form.addView(Ui.text(context, context.getString(R.string.desk_zone_dimensions_help),
                15, Ui.MUTED, false));

        SeekBar width = addDimension(form, R.string.desk_zone_width, size.widthCm(), 16, 80);
        SeekBar depth = addDimension(form, R.string.desk_zone_depth, size.depthCm(), 20, 100);
        SeekBar height = addDimension(form, R.string.desk_zone_height, size.heightCm(), 12, 60);
        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(R.string.desk_zone_resize)
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.desk_zone_apply_size, (ignored, button) ->
                        apply.accept(new DeskZone.Size(width.getProgress(), depth.getProgress(), height.getProgress())))
                .create();
        dialog.setOnDismissListener(ignored -> dismissed.run());
        dialog.show();
    }

    private static SeekBar addDimension(LinearLayout form, int name, int value, int min, int max) {
        Context context = form.getContext();
        String axis = context.getString(name);
        Ui.gap(form, 12);
        TextView label = Ui.text(context, context.getString(R.string.desk_zone_axis_value, axis, value),
                16, Ui.INK, true);
        form.addView(label);

        SeekBar slider = new SeekBar(context);
        slider.setContentDescription(axis);
        slider.setMin(min);
        slider.setMax(max);
        slider.setProgress(value);
        slider.setKeyProgressIncrement(1);
        slider.setMinimumHeight(Ui.dp(context, 44));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                label.setText(context.getString(R.string.desk_zone_axis_value, axis, progress));
            }

            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        form.addView(slider, new LinearLayout.LayoutParams(-1, -2));
        return slider;
    }
}
