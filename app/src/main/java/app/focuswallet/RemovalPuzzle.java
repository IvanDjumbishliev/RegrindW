package app.focuswallet;

import android.app.AlertDialog;
import android.content.Context;
import android.text.InputType;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;

final class RemovalPuzzle {
    private record Puzzle(String answer, String letters, String clue) {}

    private static final Puzzle[] PUZZLES = {
            new Puzzle("cloud", "U D O L C", "It can bring rain or shade."),
            new Puzzle("river", "V E R I R", "A natural stream that flows toward a lake or sea."),
            new Puzzle("piano", "N A O P I", "An instrument with black and white keys."),
            new Puzzle("lemon", "M O N E L", "A sour yellow citrus fruit."),
            new Puzzle("quilt", "T I U Q L", "A blanket made of stitched layers."),
            new Puzzle("ocean", "A C N O E", "A vast body of salt water."),
            new Puzzle("zebra", "B E A Z R", "A striped animal that looks like a horse."),
            new Puzzle("crane", "N E R A C", "A tall machine that lifts heavy loads."),
            new Puzzle("apron", "R N P A O", "You can wear it to keep your clothes clean while cooking."),
            new Puzzle("pearl", "R E L P A", "A small gem that can form inside an oyster."),
            new Puzzle("torch", "H T O C R", "A portable light, also called a flashlight."),
            new Puzzle("wheat", "T A H W E", "A grain often ground into flour for bread.")
    };

    static void show(Context context, String appLabel, BooleanSupplier removeApp) {
        LinearLayout content = Ui.column(context);
        Ui.pad(content, 24, 8, 24, 4);
        content.addView(Ui.text(context, context.getString(R.string.removal_puzzle_instructions),
                15, Ui.MUTED, false));
        Ui.gap(content, 12);
        TextView letters = Ui.text(context, "", 26, Ui.LIME, true);
        content.addView(letters);
        TextView clue = Ui.text(context, "", 15, Ui.INK, false);
        content.addView(clue);
        Ui.gap(content, 8);
        EditText answer = new EditText(context);
        answer.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        answer.setSingleLine(true);
        answer.setImeOptions(EditorInfo.IME_ACTION_DONE);
        answer.setHint(R.string.removal_puzzle_answer);
        content.addView(answer);

        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(context.getString(R.string.removal_puzzle_title, appLabel))
                .setView(content)
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.removal_puzzle_new, null)
                .setPositiveButton(R.string.removal_puzzle_solve, null)
                .create();
        int[] index = {ThreadLocalRandom.current().nextInt(PUZZLES.length)};
        Runnable showPuzzle = () -> {
            Puzzle puzzle = PUZZLES[index[0]];
            letters.setText(puzzle.letters());
            clue.setText(puzzle.clue());
            answer.setText("");
            answer.setError(null);
        };
        Runnable submit = () -> {
            if (!PUZZLES[index[0]].answer().equalsIgnoreCase(answer.getText().toString().trim())) {
                answer.setError(context.getString(R.string.removal_puzzle_wrong));
                return;
            }
            if (removeApp.getAsBoolean()) dialog.dismiss();
        };
        showPuzzle.run();
        dialog.setOnShowListener(ignored -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> submit.run());
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(view -> {
                int offset = ThreadLocalRandom.current().nextInt(1, PUZZLES.length);
                index[0] = (index[0] + offset) % PUZZLES.length;
                showPuzzle.run();
            });
        });
        answer.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            submit.run();
            return true;
        });
        answer.requestFocus();
        dialog.show();
    }
}
