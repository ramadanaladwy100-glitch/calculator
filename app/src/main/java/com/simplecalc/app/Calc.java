package com.simplecalc.app;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/** Small expression evaluator: + - * / and postfix %. */
public final class Calc {
    private final String s;
    private int i;

    private Calc(String s) {
        this.s = s;
    }

    public static String eval(String expr) {
        try {
            String clean = expr.replace("−", "-").replace("×", "*").replace("÷", "/").replace(" ", "");
            if (clean.isEmpty()) return "0";
            Calc c = new Calc(clean);
            BigDecimal v = c.expr();
            if (c.i < c.s.length()) return "خطأ";
            return format(v);
        } catch (Exception e) {
            return "خطأ";
        }
    }

    private BigDecimal expr() {
        BigDecimal v = term();
        while (i < s.length() && (s.charAt(i) == '+' || s.charAt(i) == '-')) {
            char op = s.charAt(i++);
            BigDecimal r = term();
            v = op == '+' ? v.add(r) : v.subtract(r);
        }
        return v;
    }

    private BigDecimal term() {
        BigDecimal v = factor();
        while (i < s.length() && (s.charAt(i) == '*' || s.charAt(i) == '/')) {
            char op = s.charAt(i++);
            BigDecimal r = factor();
            if (op == '*') {
                v = v.multiply(r);
            } else {
                if (r.signum() == 0) throw new ArithmeticException("div0");
                v = v.divide(r, MathContext.DECIMAL64);
            }
        }
        return v;
    }

    private BigDecimal factor() {
        if (i < s.length() && s.charAt(i) == '-') {
            i++;
            return factor().negate();
        }
        if (i < s.length() && s.charAt(i) == '+') {
            i++;
            return factor();
        }
        int start = i;
        while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.')) i++;
        if (start == i) throw new IllegalArgumentException("number expected");
        BigDecimal v = new BigDecimal(s.substring(start, i));
        while (i < s.length() && s.charAt(i) == '%') {
            i++;
            v = v.divide(BigDecimal.valueOf(100), MathContext.DECIMAL64);
        }
        return v;
    }

    private static String format(BigDecimal v) {
        BigDecimal r = v.round(new MathContext(12, RoundingMode.HALF_UP)).stripTrailingZeros();
        if (r.scale() < 0) r = r.setScale(0);
        String out = r.toPlainString();
        if (out.length() > 15) {
            out = r.round(new MathContext(9, RoundingMode.HALF_UP)).toString();
        }
        if (out.startsWith(".")) out = "0" + out;
        if (out.startsWith("-.")) out = "-0" + out.substring(1);
        return out;
    }
}
