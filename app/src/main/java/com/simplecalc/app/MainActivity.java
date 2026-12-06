package com.simplecalc.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import javax.crypto.SecretKey;

/** Looks and behaves like a plain calculator. The secret code plus "=" opens the vault. */
public class MainActivity extends Activity {
    private static final String[][] KEYS = {
            {"C", "⌫", "%", "÷"},
            {"7", "8", "9", "×"},
            {"4", "5", "6", "−"},
            {"1", "2", "3", "+"},
            {"±", "0", ".", "="}
    };

    private TextView display;
    private final StringBuilder expr = new StringBuilder();
    private boolean justEvaluated = false;
    private VaultPrefs prefs;
    private boolean setupShown = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new VaultPrefs(this);
        setContentView(build());
        if (!prefs.isCodeSet() && !setupShown) {
            setupShown = true;
            showSetupDialog();
        }
    }

    private View build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setFitsSystemWindows(true);

        display = new TextView(this);
        display.setText("0");
        display.setTextColor(Ui.TEXT);
        display.setTextSize(46);
        display.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        display.setSingleLine(true);
        display.setEllipsize(TextUtils.TruncateAt.START);
        display.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        display.setPadding(Ui.dp(this, 24), Ui.dp(this, 8), Ui.dp(this, 24), Ui.dp(this, 24));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(display, dlp);

        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(4);
        grid.setRowCount(5);
        grid.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        grid.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 8), Ui.dp(this, 16));
        for (int r = 0; r < KEYS.length; r++) {
            for (int c = 0; c < 4; c++) {
                final String label = KEYS[r][c];
                TextView key = makeKey(label);
                GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                        GridLayout.spec(r, 1f), GridLayout.spec(c, 1f));
                lp.width = 0;
                lp.height = 0;
                int m = Ui.dp(this, 5);
                lp.setMargins(m, m, m, m);
                grid.addView(key, lp);
            }
        }
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 4.2f);
        root.addView(grid, glp);
        return root;
    }

    private TextView makeKey(final String label) {
        TextView v = new TextView(this);
        v.setText(label);
        v.setGravity(Gravity.CENTER);
        v.setTextSize(24);
        v.setTextColor(isOperator(label) ? 0xFF16130E : Ui.TEXT);
        int color;
        if ("=".equals(label)) {
            color = Ui.KEY_EQ;
        } else if (isOperator(label)) {
            color = Ui.KEY_OP;
        } else if (label.matches("[0-9.]")) {
            color = Ui.KEY_DIGIT;
        } else {
            color = Ui.KEY_FUNC;
        }
        float radius = Ui.dp(this, label.matches("[0-9.]") ? 28 : 24);
        v.setBackground(Ui.pressable(this, Ui.round(color, radius)));
        v.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                onKey(label);
            }
        });
        return v;
    }

    private static boolean isOperator(String s) {
        return "÷".equals(s) || "×".equals(s) || "−".equals(s) || "+".equals(s);
    }

    private void onKey(String k) {
        switch (k) {
            case "C":
                expr.setLength(0);
                justEvaluated = false;
                update();
                return;
            case "⌫":
                if (expr.length() > 0) expr.deleteCharAt(expr.length() - 1);
                update();
                return;
            case "=":
                equalsPressed();
                return;
            case "±":
                toggleSign();
                update();
                return;
            case "÷":
                pushOperator("/");
                return;
            case "×":
                pushOperator("*");
                return;
            case "−":
                pushOperator("-");
                return;
            case "+":
                pushOperator("+");
                return;
            default:
                append(k);
        }
    }

    private void append(String k) {
        if (justEvaluated) {
            justEvaluated = false;
            if (!".".equals(k) && !"%".equals(k)) expr.setLength(0);
        }
        if (expr.length() >= 24) return;
        if (".".equals(k)) {
            String tail = trailingNumber();
            if (tail.contains(".")) return;
            if (tail.isEmpty()) {
                expr.append("0.");
                update();
                return;
            }
        }
        if ("%".equals(k)) {
            if (trailingNumber().isEmpty()) return;
        }
        expr.append(k);
        update();
    }

    private void pushOperator(String op) {
        if (expr.length() == 0) {
            if ("-".equals(op)) {
                expr.append("-");
                update();
            }
            return;
        }
        justEvaluated = false;
        char last = expr.charAt(expr.length() - 1);
        String ops = "+-*/";
        if (ops.indexOf(last) >= 0) {
            if ("-".equals(op) && last != '-') {
                expr.append(op);
            } else {
                expr.setCharAt(expr.length() - 1, op.charAt(0));
            }
        } else {
            expr.append(op);
        }
        update();
    }

    private void toggleSign() {
        String tail = trailingNumber();
        if (tail.isEmpty()) return;
        int start = expr.length() - tail.length();
        if (start > 0 && expr.charAt(start - 1) == '-'
                && (start - 1 == 0 || "+-*/".indexOf(expr.charAt(start - 2)) >= 0)) {
            expr.deleteCharAt(start - 1);
        } else {
            expr.insert(start, '-');
        }
    }

    private String trailingNumber() {
        int i = expr.length();
        while (i > 0) {
            char ch = expr.charAt(i - 1);
            if (Character.isDigit(ch) || ch == '.') i--;
            else break;
        }
        return expr.substring(i);
    }

    private void update() {
        if (expr.length() == 0) {
            display.setText("0");
            return;
        }
        display.setText(pretty(expr.toString()));
    }

    private static String pretty(String s) {
        return s.replace("*", "×").replace("/", "÷").replace("-", "−");
    }

    private void equalsPressed() {
        String raw = expr.toString();
        if (raw.length() >= 4 && raw.matches("[0-9]+") && prefs.isCodeSet()) {
            if (tryUnlock(raw)) {
                expr.setLength(0);
                update();
                return;
            }
        }
        String result = Calc.eval(raw);
        display.setText(result);
        expr.setLength(0);
        justEvaluated = !"خطأ".equals(result);
        if (justEvaluated) expr.append(result);
    }

    private boolean tryUnlock(String code) {
        SecretKey master = prefs.unwrap(code);
        if (master == null) return false;
        VaultStore.get(this).open(master);
        startActivity(new Intent(this, VaultActivity.class));
        return true;
    }

    private void showSetupDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int p = Ui.dp(this, 20);
        box.setPadding(p, p, p, 0);

        TextView hint = new TextView(this);
        hint.setText("اختار كود سري للخزنة (٤ أرقام على الأقل).\nهتكتبه هنا في الآلة وبعدها = والخزنة هتفتح.");
        hint.setTextColor(Ui.TEXT_DIM);
        hint.setTextSize(14);
        box.addView(hint);

        final EditText first = new EditText(this);
        first.setHint("الكود السري");
        first.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        box.addView(first);

        final EditText second = new EditText(this);
        second.setHint("أعد كتابة الكود");
        second.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        box.addView(second);

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("إعداد الخزنة")
                .setView(box)
                .setPositiveButton("حفظ", null)
                .setNegativeButton("لاحقاً", null)
                .create();
        dialog.setOnShowListener(new android.content.DialogInterface.OnShowListener() {
            @Override
            public void onShow(android.content.DialogInterface d) {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        String a = first.getText().toString().trim();
                        String b = second.getText().toString().trim();
                        if (a.length() < 4) {
                            Toast.makeText(MainActivity.this, "الكود ٤ أرقام على الأقل", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (!a.equals(b)) {
                            Toast.makeText(MainActivity.this, "الكودين مش زي بعض", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        try {
                            prefs.setCode(a);
                            dialog.dismiss();
                            Toast.makeText(MainActivity.this, "تم. اكتب الكود وبعده = لفتح الخزنة", Toast.LENGTH_LONG).show();
                        } catch (Exception e) {
                            Toast.makeText(MainActivity.this, "حصلت مشكلة، جرب تاني", Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }
        });
        dialog.show();
    }
}
