package com.obtuse.busboard;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;

import java.util.HashMap;
import java.util.Map;

/**
 * Renders authentic Solari / Vestaboard mechanical split-flap tiles with
 * 3D folding top/bottom leaf animation, split hinge gap, and subtle lighting.
 */
public final class SplitFlapRenderer {
    private static final long FLIP_DURATION_MS = 190L;

    public interface OnFlipListener {
        void onFlapFlipped();
    }

    private static final class TileState {
        String prev = "";
        String curr = "";
        long flipStartMs = 0L;
    }

    private final Map<String, TileState> tiles = new HashMap<>();
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private long lastSoundMs = 0L;

    public SplitFlapRenderer() {
        textPaint.setSubpixelText(true);
        textPaint.setLinearText(true);
        textPaint.setFontFeatureSettings("tnum");
    }

    public void triggerCascadeFlip() {
        long now = System.currentTimeMillis();
        int i = 0;
        for (TileState st : tiles.values()) {
            st.prev = " ";
            st.flipStartMs = now + (i % 6) * 35L;
            i++;
        }
    }

    public void drawFlap(Canvas canvas, String key, String value, RectF rect,
                         int topColor, int bottomColor, int textColor,
                         float textSize, Typeface tf, float radius,
                         OnFlipListener listener) {
        long now = System.currentTimeMillis();
        TileState st = tiles.get(key);
        if (st == null) {
            st = new TileState();
            st.prev = value;
            st.curr = value;
            st.flipStartMs = 0L;
            tiles.put(key, st);
        } else if (!value.equals(st.curr)) {
            st.prev = st.curr;
            st.curr = value;
            st.flipStartMs = now;
            if (listener != null && (now - lastSoundMs) > 120L) {
                lastSoundMs = now;
                listener.onFlapFlipped();
            }
        }

        float progress = 1f;
        if (st.flipStartMs > 0L) {
            long elapsed = now - st.flipStartMs;
            if (elapsed < 0L) {
                progress = 0f;
            } else if (elapsed < FLIP_DURATION_MS) {
                progress = elapsed / (float) FLIP_DURATION_MS;
            } else {
                progress = 1f;
            }
        }

        float midY = rect.centerY();
        textPaint.setTypeface(tf);
        textPaint.setTextSize(textSize);
        textPaint.setColor(textColor);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float textBaseline = midY - (fm.ascent + fm.descent) / 2f;

        if (progress >= 1f) {
            drawStaticHalf(canvas, rect, true, topColor, st.curr, textBaseline, radius);
            drawStaticHalf(canvas, rect, false, bottomColor, st.curr, textBaseline, radius);
        } else if (progress < 0.5f) {
            // Top half of NEW char revealed behind; bottom half still shows OLD char
            drawStaticHalf(canvas, rect, true, topColor, st.curr, textBaseline, radius);
            drawStaticHalf(canvas, rect, false, bottomColor, st.prev, textBaseline, radius);

            // Folding top leaf of OLD char rotating down toward hinge
            float fold = progress * 2f; // 0 -> 1
            float scaleY = (float) Math.cos(fold * Math.PI * 0.5);
            canvas.save();
            canvas.clipRect(rect.left, rect.top, rect.right, midY);
            canvas.scale(1f, Math.max(0.02f, scaleY), rect.centerX(), midY);
            drawStaticHalf(canvas, rect, true, topColor, st.prev, textBaseline, radius);
            // Darken leaf as it tilts away from overhead light
            int shadeAlpha = (int) (fold * 115f);
            shadePaint.setColor(shadeAlpha << 24);
            canvas.drawRoundRect(rect, radius, radius, shadePaint);
            canvas.restore();
        } else {
            // Top half shows NEW char; bottom half still shows OLD char until unfolding leaf covers it
            drawStaticHalf(canvas, rect, true, topColor, st.curr, textBaseline, radius);
            drawStaticHalf(canvas, rect, false, bottomColor, st.prev, textBaseline, radius);

            // Unfolding bottom leaf of NEW char swinging down from hinge
            float unfold = (progress - 0.5f) * 2f; // 0 -> 1
            float scaleY = (float) Math.sin(unfold * Math.PI * 0.5);
            canvas.save();
            canvas.clipRect(rect.left, midY, rect.right, rect.bottom);
            canvas.scale(1f, Math.max(0.02f, scaleY), rect.centerX(), midY);
            drawStaticHalf(canvas, rect, false, bottomColor, st.curr, textBaseline, radius);
            int shadeAlpha = (int) ((1f - unfold) * 95f);
            shadePaint.setColor(shadeAlpha << 24);
            canvas.drawRoundRect(rect, radius, radius, shadePaint);
            canvas.restore();
        }

        // Crisp center hinge gap & tiny side hinge pins
        float gapHalf = Math.max(1.2f, rect.height() * 0.016f);
        fillPaint.setColor(0xFF0A0B0D);
        canvas.drawRect(rect.left, midY - gapHalf, rect.right, midY + gapHalf, fillPaint);

        // Subtle metallic hinge notches on left/right edges
        float pinW = Math.max(3f, rect.width() * 0.055f);
        float pinH = Math.max(5f, rect.height() * 0.09f);
        fillPaint.setColor(0xFF14161A);
        canvas.drawRect(rect.left, midY - pinH / 2f, rect.left + pinW, midY + pinH / 2f, fillPaint);
        canvas.drawRect(rect.right - pinW, midY - pinH / 2f, rect.right, midY + pinH / 2f, fillPaint);
    }

    private void drawStaticHalf(Canvas canvas, RectF rect, boolean isTop, int bgColor,
                                String text, float textBaseline, float radius) {
        float midY = rect.centerY();
        canvas.save();
        if (isTop) {
            canvas.clipRect(rect.left, rect.top, rect.right, midY);
        } else {
            canvas.clipRect(rect.left, midY, rect.right, rect.bottom);
        }
        fillPaint.setColor(bgColor);
        canvas.drawRoundRect(rect, radius, radius, fillPaint);

        if (text != null && !text.isEmpty()) {
            float tw = textPaint.measureText(text);
            canvas.drawText(text, rect.centerX() - tw / 2f, textBaseline, textPaint);
        }
        canvas.restore();
    }
}
