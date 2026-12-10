package com.obtuse.busboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

import java.util.Locale;

public class ScheduleTimelineView extends View {
    private final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Typeface tfRegular;
    private final Typeface tfMedium;
    private final Typeface tfSemiBold;
    private final Typeface tfBold;

    private int startH = 8, startM = 50;
    private int endH = 9, endM = 20;
    private boolean isLightMode = true;

    public ScheduleTimelineView(Context ctx) {
        super(ctx);
        tfRegular = Fonts.regular(ctx);
        tfMedium = Fonts.medium(ctx);
        tfSemiBold = Fonts.semiBold(ctx);
        tfBold = Fonts.bold(ctx);
        textPaint.setSubpixelText(true);
    }

    public void setSchedule(int startH, int startM, int endH, int endM, boolean isLightMode) {
        this.startH = startH;
        this.startM = startM;
        this.endH = endH;
        this.endM = endM;
        this.isLightMode = isLightMode;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        int bgColor = isLightMode ? 0xFFD5D7D2 : 0xFF1F2736;
        int primaryText = isLightMode ? 0xFF151922 : 0xFFE0E4EC;
        int secondaryText = isLightMode ? 0xFF525A66 : 0xFF8E9BB0;
        int mutedText = isLightMode ? 0xFF6B7380 : 0xFF64748B;
        int accent = isLightMode ? 0xFF1E50D8 : 0xFF60A5FA;
        int accentBg = isLightMode ? 0x1E1E50D8 : 0x2660A5FA;
        int trackBg = isLightMode ? 0xFFC0C3BB : 0xFF2C364A;

        // Flat, borderless card container
        cardPaint.setColor(bgColor);
        canvas.drawRoundRect(new RectF(0f, 0f, w, h), 18f, 18f, cardPaint);

        float padX = 26f;

        textPaint.setTypeface(tfMedium);
        textPaint.setFontFeatureSettings(null);
        textPaint.setTextSize(21f);
        textPaint.setColor(secondaryText);
        textPaint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("자동 켜짐", padX, 36f, textPaint);

        textPaint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText("자동 꺼짐", w - padX, 36f, textPaint);

        String startStr = String.format(Locale.KOREA, "%02d:%02d", startH, startM);
        String endStr = String.format(Locale.KOREA, "%02d:%02d", endH, endM);

        textPaint.setTypeface(tfBold);
        textPaint.setFontFeatureSettings("tnum");
        textPaint.setTextSize(44f);
        textPaint.setColor(primaryText);
        textPaint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(startStr, padX, 86f, textPaint);

        textPaint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(endStr, w - padX, 86f, textPaint);

        // Duration pill
        int sMin = startH * 60 + startM;
        int eMin = endH * 60 + endM;
        int diff = eMin - sMin;
        if (diff <= 0) diff += 1440;
        String durStr;
        if (diff >= 60 && diff % 60 == 0) {
            durStr = (diff / 60) + "시간";
        } else if (diff >= 60) {
            durStr = (diff / 60) + "시간 " + (diff % 60) + "분";
        } else {
            durStr = diff + "분";
        }

        textPaint.setTypeface(tfSemiBold);
        textPaint.setTextSize(21f);
        textPaint.setTextAlign(Paint.Align.CENTER);
        float durW = textPaint.measureText(durStr);
        float pillW = durW + 30f;
        float pillH = 36f;
        float pillCy = 68f;
        RectF pill = new RectF(w / 2f - pillW / 2f, pillCy - pillH / 2f, w / 2f + pillW / 2f, pillCy + pillH / 2f);
        barPaint.setColor(accentBg);
        canvas.drawRoundRect(pill, pillH / 2f, pillH / 2f, barPaint);
        textPaint.setColor(accent);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        canvas.drawText(durStr, w / 2f, pillCy - (fm.ascent + fm.descent) / 2f, textPaint);

        // 24-hour timeline bar
        float barTop = 112f;
        float barH = 10f;
        float barLeft = padX;
        float barRight = w - padX;
        float barW = barRight - barLeft;

        barPaint.setColor(trackBg);
        canvas.drawRoundRect(new RectF(barLeft, barTop, barRight, barTop + barH), barH / 2f, barH / 2f, barPaint);

        barPaint.setColor(accent);
        float sFrac = sMin / 1440f;
        float eFrac = eMin / 1440f;
        float minSegW = 14f;
        if (eMin > sMin) {
            float x1 = barLeft + barW * sFrac;
            float x2 = Math.max(x1 + minSegW, barLeft + barW * eFrac);
            if (x2 > barRight) {
                x2 = barRight;
                x1 = Math.max(barLeft, x2 - minSegW);
            }
            canvas.drawRoundRect(new RectF(x1, barTop, x2, barTop + barH), barH / 2f, barH / 2f, barPaint);
        } else {
            float x1 = barLeft + barW * sFrac;
            canvas.drawRoundRect(new RectF(x1, barTop, barRight, barTop + barH), barH / 2f, barH / 2f, barPaint);
            float x2 = Math.max(barLeft + 10f, barLeft + barW * eFrac);
            canvas.drawRoundRect(new RectF(barLeft, barTop, x2, barTop + barH), barH / 2f, barH / 2f, barPaint);
        }

        textPaint.setTypeface(tfRegular);
        textPaint.setTextSize(17f);
        textPaint.setColor(mutedText);
        String[] ticks = {"00", "06", "12", "18", "24"};
        for (int i = 0; i < ticks.length; i++) {
            float tx = barLeft + barW * (i / 4f);
            if (i == 0) textPaint.setTextAlign(Paint.Align.LEFT);
            else if (i == 4) textPaint.setTextAlign(Paint.Align.RIGHT);
            else textPaint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(ticks[i], tx, barTop + barH + 24f, textPaint);
        }
    }
}
