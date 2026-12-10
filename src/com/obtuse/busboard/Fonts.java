package com.obtuse.busboard;

import android.content.Context;
import android.graphics.Typeface;

public final class Fonts {
    private static Typeface regular;
    private static Typeface medium;
    private static Typeface semiBold;
    private static Typeface bold;

    private Fonts() {}

    public static void init(Context ctx) {
        if (regular != null) return;
        regular = load(ctx, "fonts/Pretendard-Regular.otf", Typeface.NORMAL);
        medium = load(ctx, "fonts/Pretendard-Medium.otf", Typeface.NORMAL);
        semiBold = load(ctx, "fonts/Pretendard-SemiBold.otf", Typeface.BOLD);
        bold = load(ctx, "fonts/Pretendard-Bold.otf", Typeface.BOLD);
    }

    private static Typeface load(Context ctx, String path, int fallbackStyle) {
        try {
            return Typeface.createFromAsset(ctx.getAssets(), path);
        } catch (Throwable t) {
            return Typeface.create("sans-serif", fallbackStyle);
        }
    }

    public static Typeface regular(Context ctx) { init(ctx); return regular; }
    public static Typeface medium(Context ctx) { init(ctx); return medium; }
    public static Typeface semiBold(Context ctx) { init(ctx); return semiBold; }
    public static Typeface bold(Context ctx) { init(ctx); return bold; }
}
