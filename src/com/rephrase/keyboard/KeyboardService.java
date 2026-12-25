package com.rephrase.keyboard;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class KeyboardService extends InputMethodService {
    private static final int LIMIT = 8000;
    private static final String[] STYLE_NAMES = {"Natural", "Fix only", "Formal", "Friendly", "Shorter"};
    private static final String[] STYLES = {
        "Rephrase it so it reads clearly and naturally.",
        "Fix only spelling, grammar and punctuation; change nothing else.",
        "Rephrase it in a polite, professional tone.",
        "Rephrase it in a warm, casual, friendly tone.",
        "Rephrase it to be noticeably shorter."
    };
    private static final String[] LETTERS = {"qwertyuiop", "asdfghjkl", "zxcvbnm"};
    private static final String[] SYMBOLS = {"1234567890", "@#$_&-+()/", "*\"':;!?"};
    private static final String[] MORE = {"~`|•√π÷×={}", "£€¥^°%[]<>", "\\©®™¿¡…"};

    private final Handler main = new Handler(Looper.getMainLooper());
    private LinearLayout root;
    private TextView rephraseKey, shiftView;
    private final java.util.List<TextView> letterKeys = new java.util.ArrayList<TextView>();
    private int page;            // 0 letters, 1 symbols, 2 more symbols
    private int shift;           // 0 off, 1 once, 2 caps lock
    private long lastShiftTap;
    private boolean busy;
    private int session;         // changes whenever the text field changes
    private String undoOriginal, undoResult;

    @Override
    public View onCreateInputView() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(32, 33, 36));
        root.setPadding(dp(3), dp(4), dp(3), dp(8));
        draw();
        return root;
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        if (!restarting) {
            session++;
            busy = false;
            undoOriginal = undoResult = null;
            int cls = info.inputType & InputType.TYPE_MASK_CLASS;
            page = cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE
                    || cls == InputType.TYPE_CLASS_DATETIME ? 1 : 0;
            shift = 0;
        }
        autoShift();
        draw();
    }

    @Override
    public void onFinishInput() {
        super.onFinishInput();
        session++;
        busy = false;
        undoOriginal = undoResult = null;
    }

    @Override
    public boolean onEvaluateFullscreenMode() {
        return false;
    }

    // ---------- layout ----------

    private void draw() {
        if (root == null) return;
        root.removeAllViews();
        letterKeys.clear();
        shiftView = null;
        SharedPreferences p = prefs();
        final int style = p.getInt("style", 0) % STYLES.length;

        LinearLayout bar = row(42);
        rephraseKey = key(bar, busy ? "Rephrasing…" : "✨ Rephrase", 4, Color.rgb(79, 70, 229), new Runnable() {
            public void run() { rephrase(); }
        });
        key(bar, STYLE_NAMES[style], 2.5f, Color.rgb(60, 64, 67), new Runnable() {
            public void run() { prefs().edit().putInt("style", (style + 1) % STYLES.length).apply(); draw(); }
        });
        key(bar, "↶ Undo", 2, Color.rgb(60, 64, 67), new Runnable() {
            public void run() { undo(); }
        });
        key(bar, "⚙", 1, Color.rgb(60, 64, 67), new Runnable() {
            public void run() {
                startActivity(new Intent(KeyboardService.this, SettingsActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
        });

        String[] rows = page == 0 ? LETTERS : page == 1 ? SYMBOLS : MORE;
        for (int r = 0; r < 3; r++) {
            LinearLayout line = row(50);
            if (r == 1 && page == 0) space(line, 0.5f);
            if (r == 2) {
                String label = page == 0 ? shiftLabel() : page == 1 ? "=\\<" : "?123";
                shiftView = key(line, label, 1.5f, dark(), new Runnable() {
                    public void run() { shiftKey(); }
                });
            }
            for (int i = 0; i < rows[r].length(); i++) {
                char ch = rows[r].charAt(i);
                if (page == 0) letterKey(line, ch);
                else charKey(line, String.valueOf(ch), 1);
            }
            if (r == 1 && page == 0) space(line, 0.5f);
            if (r == 2) repeating(key(line, "⌫", 1.5f, dark(), null), new Runnable() {
                public void run() { sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL); autoShiftLater(); }
            });
        }

        LinearLayout bottom = row(50);
        key(bottom, page == 0 ? "?123" : "ABC", 1.5f, dark(), new Runnable() {
            public void run() { page = page == 0 ? 1 : 0; draw(); }
        });
        charKey(bottom, ",", 1);
        key(bottom, "🌐", 1, dark(), new Runnable() {
            public void run() { ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE)).showInputMethodPicker(); }
        });
        charKey(bottom, " ", 4);
        charKey(bottom, ".", 1);
        key(bottom, "⏎", 1.5f, dark(), new Runnable() {
            public void run() { enter(); }
        });
    }

    private String shiftLabel() { return shift == 2 ? "⇪" : shift == 1 ? "⬆" : "⇧"; }

    private void letterKey(LinearLayout line, final char ch) {
        TextView v = key(line, String.valueOf(shift > 0 ? Character.toUpperCase(ch) : ch), 1, Color.rgb(78, 82, 87),
                new Runnable() {
                    public void run() { type(String.valueOf(shift > 0 ? Character.toUpperCase(ch) : ch)); }
                });
        v.setTag(ch);
        letterKeys.add(v);
    }

    private void relabel() {
        if (page != 0) return;
        for (TextView v : letterKeys) {
            char ch = (Character) v.getTag();
            v.setText(String.valueOf(shift > 0 ? Character.toUpperCase(ch) : ch));
        }
        if (shiftView != null) shiftView.setText(shiftLabel());
    }

    private int dark() { return Color.rgb(60, 64, 67); }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private LinearLayout row(int height) {
        LinearLayout line = new LinearLayout(this);
        line.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        root.addView(line, new LinearLayout.LayoutParams(-1, dp(height)));
        return line;
    }

    private void space(LinearLayout line, float weight) {
        line.addView(new View(this), new LinearLayout.LayoutParams(0, -1, weight));
    }

    private GradientDrawable shape(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(6));
        return d;
    }

    private TextView key(LinearLayout line, String label, float weight, int color, final Runnable action) {
        TextView v = new TextView(this);
        v.setText(label);
        v.setTextColor(Color.WHITE);
        v.setTextSize(label.length() > 2 ? 15 : 21);
        v.setGravity(Gravity.CENTER);
        v.setSingleLine();
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_pressed}, shape(Color.rgb(138, 144, 153)));
        bg.addState(new int[]{}, shape(color));
        v.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, weight);
        lp.setMargins(dp(2), dp(3), dp(2), dp(3));
        line.addView(v, lp);
        if (action != null) v.setOnClickListener(new View.OnClickListener() {
            public void onClick(View view) {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                action.run();
            }
        });
        return v;
    }

    private void charKey(LinearLayout line, final String text, float weight) {
        key(line, text.equals(" ") ? "space" : text, weight, text.equals(" ") ? Color.rgb(95, 99, 104) : Color.rgb(78, 82, 87),
                new Runnable() {
                    public void run() { type(text); }
                });
    }

    private void repeating(final TextView v, final Runnable action) {
        final Runnable loop = new Runnable() {
            public void run() {
                if (!v.isAttachedToWindow() && !v.isPressed()) return;
                action.run();
                main.postDelayed(this, 50);
            }
        };
        v.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View view, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    view.setPressed(true);
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    action.run();
                    main.postDelayed(loop, 400);
                } else if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                    view.setPressed(false);
                    main.removeCallbacks(loop);
                }
                return true;
            }
        });
    }

    // ---------- typing ----------

    private void type(String text) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        ic.commitText(text, 1);
        if (shift == 1) { shift = 0; relabel(); }
        autoShiftLater();
    }

    private void shiftKey() {
        if (page != 0) {
            page = page == 1 ? 2 : 1;
            draw();
        } else {
            long now = System.currentTimeMillis();
            if (shift == 1 && now - lastShiftTap < 400) shift = 2;
            else shift = shift == 0 ? 1 : 0;
            lastShiftTap = now;
            relabel();
        }
    }

    private void autoShift() {
        InputConnection ic = getCurrentInputConnection();
        EditorInfo info = getCurrentInputEditorInfo();
        if (shift == 2 || ic == null || info == null || info.inputType == InputType.TYPE_NULL) return;
        shift = ic.getCursorCapsMode(info.inputType) != 0 ? 1 : 0;
    }

    private final Runnable updateShift = new Runnable() {
        public void run() { autoShift(); relabel(); }
    };

    private void autoShiftLater() {
        // Posted so the app has applied the edit before the cursor is examined.
        main.removeCallbacks(updateShift);
        main.post(updateShift);
    }

    private void enter() {
        InputConnection ic = getCurrentInputConnection();
        EditorInfo info = getCurrentInputEditorInfo();
        if (ic == null || info == null) return;
        int action = info.imeOptions & EditorInfo.IME_MASK_ACTION;
        if ((info.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0
                && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(action);
        } else {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER);
        }
    }

    // ---------- rephrase ----------

    /** {before cursor, selection, after cursor}, or null if the field cannot be read. */
    private String[] snapshot(InputConnection ic) {
        CharSequence b = ic.getTextBeforeCursor(LIMIT, 0);
        CharSequence s = ic.getSelectedText(0);
        CharSequence a = ic.getTextAfterCursor(LIMIT, 0);
        if (b == null || a == null) return null;
        return new String[]{b.toString(), s == null ? "" : s.toString(), a.toString()};
    }

    private boolean secretField() {
        EditorInfo info = getCurrentInputEditorInfo();
        if (info == null) return true;
        int cls = info.inputType & InputType.TYPE_MASK_CLASS;
        int var = info.inputType & InputType.TYPE_MASK_VARIATION;
        if (cls == InputType.TYPE_CLASS_NUMBER) return var == InputType.TYPE_NUMBER_VARIATION_PASSWORD;
        return cls == InputType.TYPE_CLASS_TEXT && (var == InputType.TYPE_TEXT_VARIATION_PASSWORD
                || var == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                || var == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD);
    }

    private void rephrase() {
        final InputConnection ic = getCurrentInputConnection();
        if (ic == null || busy) return;
        if (secretField()) { toast("Turned off in password fields"); return; }
        ic.finishComposingText();
        final String[] old = snapshot(ic);
        if (old == null) { toast("This app does not let the keyboard read the text"); return; }
        // A selection is rephrased on its own; otherwise the whole field.
        final boolean selection = !old[1].isEmpty();
        final String text = selection ? old[1] : old[0] + old[2];
        if (text.trim().isEmpty()) { toast("Type something first"); return; }
        if (text.length() >= LIMIT) { toast("Too long: select a smaller part"); return; }

        busy = true;
        rephraseKey.setText("Rephrasing…");
        final int mine = session;
        final SharedPreferences p = prefs();
        final String style = STYLES[p.getInt("style", 0) % STYLES.length];
        new Thread(new Runnable() {
            public void run() {
                String result = null, error = null;
                try {
                    result = Ai.rephrase(p, style, text);
                } catch (Exception e) {
                    error = e.getMessage() == null ? "Could not reach the AI service" : e.getMessage();
                }
                final String r = result, err = error;
                main.post(new Runnable() {
                    public void run() {
                        if (mine != session) return;
                        busy = false;
                        rephraseKey.setText("✨ Rephrase");
                        if (err != null) toast(err);
                        else replace(old, selection, text, r);
                    }
                });
            }
        }).start();
    }

    private void replace(String[] old, boolean selection, String original, String result) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        String[] now = snapshot(ic);
        if (now == null || !now[0].equals(old[0]) || !now[1].equals(old[1]) || !now[2].equals(old[2])) {
            toast("Text changed while waiting, so nothing was replaced");
            return;
        }
        ic.beginBatchEdit();
        if (!selection) ic.deleteSurroundingText(old[0].length(), old[2].length());
        ic.commitText(result, 1);
        ic.endBatchEdit();
        undoOriginal = original;
        undoResult = result;
    }

    private void undo() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null || undoResult == null) { toast("Nothing to undo"); return; }
        CharSequence before = ic.getTextBeforeCursor(undoResult.length(), 0);
        if (before == null || !undoResult.contentEquals(before)) {
            toast("Put the cursor right after the rephrased text to undo");
            return;
        }
        ic.beginBatchEdit();
        ic.deleteSurroundingText(undoResult.length(), 0);
        ic.commitText(undoOriginal, 1);
        ic.endBatchEdit();
        undoOriginal = undoResult = null;
    }

    private SharedPreferences prefs() { return getSharedPreferences("settings", MODE_PRIVATE); }

    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }
}
