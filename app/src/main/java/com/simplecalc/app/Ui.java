package com.simplecalc.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;

public final class Ui {
    public static final int BG = 0xFF0E0F12;
    public static final int CARD = 0xFF1B1C21;
    public static final int KEY_DIGIT = 0xFF24252B;
    public static final int KEY_FUNC = 0xFF303138;
    public static final int KEY_OP = 0xFFE8912A;
    public static final int KEY_EQ = 0xFFF0A03C;
    public static final int TEXT = 0xFFF4F4F6;
    public static final int TEXT_DIM = 0xFF9A9CA5;

    private Ui() {}

    public static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics()));
    }

    public static GradientDrawable round(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    public static GradientDrawable stroke(int color, int strokeColor, float radiusPx, int strokePx) {
        GradientDrawable g = round(color, radiusPx);
        g.setStroke(strokePx, strokeColor);
        return g;
    }

    public static RippleDrawable pressable(Context c, GradientDrawable bg) {
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), bg, null);
    }

    public static int color(String hex) {
        return Color.parseColor(hex);
    }
}
