package com.obtuse.busboard;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class BusBoardView extends View {
    public static final int THEME_LIGHT = 0;
    public static final int THEME_DARK = 1;
    public static final int THEME_FLAP = 2;

    // Projector-safe palettes: max RGB channel <= 0xE4 (~89% white ceiling)
    private static final int LIGHT_BG = 0xFFD0D2CE;
    private static final int LIGHT_CARD = 0xFFE2E4E0;
    private static final int LIGHT_SUB_SURFACE = 0xFFD5D7D2;
    private static final int LIGHT_TEXT_PRIMARY = 0xFF151922;
    private static final int LIGHT_TEXT_SECONDARY = 0xFF525A66;
    private static final int LIGHT_TEXT_MUTED = 0xFF6B7380;
    private static final int LIGHT_TRUNK = 0xFFB8BBB3;
    private static final int LIGHT_ACCENT = 0xFF1E50D8;
    private static final int LIGHT_URGENT = 0xFFCC2929;
    private static final int LIGHT_TARGET = 0xFFC96A04;
    private static final int LIGHT_ON_COLOR = 0xFFE3E4E0;

    private static final int DARK_BG = 0xFF0D1117;
    private static final int DARK_CARD = 0xFF171D28;
    private static final int DARK_SUB_SURFACE = 0xFF202838;
    private static final int DARK_TEXT_PRIMARY = 0xFFE0E4EC;
    private static final int DARK_TEXT_SECONDARY = 0xFF8E9BB0;
    private static final int DARK_TEXT_MUTED = 0xFF69768C;
    private static final int DARK_TRUNK = 0xFF334155;
    private static final int DARK_ACCENT = 0xFF60A5FA;
    private static final int DARK_URGENT = 0xFFEF6464;
    private static final int DARK_TARGET = 0xFFF5A623;
    private static final int DARK_ON_COLOR = 0xFFE2E6EC;

    // Solari Split-Flap Matte Charcoal & Warm Ivory Palette
    private static final int FLAP_BG = 0xFF0E0F12;
    private static final int FLAP_CARD = 0xFF16181C;
    private static final int FLAP_SUB_SURFACE = 0xFF1D2026;
    private static final int FLAP_TILE_TOP = 0xFF262930;
    private static final int FLAP_TILE_BOT = 0xFF1F2228;
    private static final int FLAP_TEXT_IVORY = 0xFFE2DFD5;
    private static final int FLAP_TEXT_SECONDARY = 0xFF91949C;
    private static final int FLAP_TEXT_MUTED = 0xFF686C75;
    private static final int FLAP_TRUNK = 0xFF32363E;
    private static final int FLAP_ACCENT = 0xFFE5A93C;
    private static final int FLAP_URGENT = 0xFFE56345;

    public static final int ROUTE_5517_COLOR = 0xFF1F8A4C;
    public static final int ROUTE_651_COLOR = 0xFF2557E5;

    private final Paint bgPaint = new Paint();
    private final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pulsePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

    private final SplitFlapRenderer flapRenderer = new SplitFlapRenderer();
    private SplitFlapRenderer.OnFlipListener flipListener;

    private final Typeface tfRegular;
    private final Typeface tfMedium;
    private final Typeface tfSemiBold;
    private final Typeface tfBold;

    private final SimpleDateFormat hmFmt = new SimpleDateFormat("HH:mm", Locale.KOREA);
    private final SimpleDateFormat secFmt = new SimpleDateFormat(":ss", Locale.KOREA);
    private final SimpleDateFormat hmsCompactFmt = new SimpleDateFormat("HHmmss", Locale.KOREA);

    private Bitmap badge5517Up;
    private Bitmap badge5517Down;
    private Bitmap badge651Up;
    private Bitmap badge651Down;
    private int cachedBadgeH = 0;
    private int cachedTheme = -1;
    private int themeMode = THEME_LIGHT;

    private List<BusModels.StopNode> stops;
    private BusModels.RouteArrival r5517;
    private BusModels.RouteArrival r651;
    private float pollProgress = 0f;
    private int flashColor = 0;
    private float glowProgress = -1f;

    public BusBoardView(Context context) {
        super(context);
        tfRegular = Fonts.regular(context);
        tfMedium = Fonts.medium(context);
        tfSemiBold = Fonts.semiBold(context);
        tfBold = Fonts.bold(context);

        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeCap(Paint.Cap.ROUND);
        pulsePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        textPaint.setSubpixelText(true);
        textPaint.setLinearText(true);
    }

    public void setOnFlapFlipListener(SplitFlapRenderer.OnFlipListener listener) {
        this.flipListener = listener;
    }

    public void updateData(List<BusModels.StopNode> stops, BusModels.RouteArrival r5517,
                           BusModels.RouteArrival r651, float pollProgress) {
        this.stops = stops;
        this.r5517 = r5517;
        this.r651 = r651;
        this.pollProgress = pollProgress;
        invalidate();
    }

    public void triggerFlash(int colorHex) {
        this.flashColor = colorHex & 0x00FFFFFF;
        this.glowProgress = 0f;
        invalidate();
    }

    public int getThemeMode() {
        return themeMode;
    }

    public boolean isLightMode() {
        return themeMode == THEME_LIGHT;
    }

    public boolean isFlapMode() {
        return themeMode == THEME_FLAP;
    }

    public void setThemeMode(int mode) {
        int normalized = ((mode % 3) + 3) % 3;
        boolean enteringFlap = (normalized == THEME_FLAP && this.themeMode != THEME_FLAP);
        this.themeMode = normalized;
        if (enteringFlap) {
            flapRenderer.triggerCascadeFlip();
        }
        invalidate();
    }

    public int cycleTheme() {
        setThemeMode((themeMode + 1) % 3);
        return themeMode;
    }

    private int bgColor() {
        if (themeMode == THEME_LIGHT) return LIGHT_BG;
        if (themeMode == THEME_FLAP) return FLAP_BG;
        return DARK_BG;
    }

    private int cardBg() {
        if (themeMode == THEME_LIGHT) return LIGHT_CARD;
        if (themeMode == THEME_FLAP) return FLAP_CARD;
        return DARK_CARD;
    }

    private int subSurface() {
        if (themeMode == THEME_LIGHT) return LIGHT_SUB_SURFACE;
        if (themeMode == THEME_FLAP) return FLAP_SUB_SURFACE;
        return DARK_SUB_SURFACE;
    }

    private int textPrimary() {
        if (themeMode == THEME_LIGHT) return LIGHT_TEXT_PRIMARY;
        if (themeMode == THEME_FLAP) return FLAP_TEXT_IVORY;
        return DARK_TEXT_PRIMARY;
    }

    private int textSecondary() {
        if (themeMode == THEME_LIGHT) return LIGHT_TEXT_SECONDARY;
        if (themeMode == THEME_FLAP) return FLAP_TEXT_SECONDARY;
        return DARK_TEXT_SECONDARY;
    }

    private int textMuted() {
        if (themeMode == THEME_LIGHT) return LIGHT_TEXT_MUTED;
        if (themeMode == THEME_FLAP) return FLAP_TEXT_MUTED;
        return DARK_TEXT_MUTED;
    }

    private int accentColor() {
        if (themeMode == THEME_LIGHT) return LIGHT_ACCENT;
        if (themeMode == THEME_FLAP) return FLAP_ACCENT;
        return DARK_ACCENT;
    }

    private int urgentColor() {
        if (themeMode == THEME_LIGHT) return LIGHT_URGENT;
        if (themeMode == THEME_FLAP) return FLAP_URGENT;
        return DARK_URGENT;
    }

    private int targetColor() {
        if (themeMode == THEME_LIGHT) return LIGHT_TARGET;
        if (themeMode == THEME_FLAP) return FLAP_ACCENT;
        return DARK_TARGET;
    }

    private int onColorText() {
        if (themeMode == THEME_LIGHT) return LIGHT_ON_COLOR;
        if (themeMode == THEME_FLAP) return FLAP_TEXT_IVORY;
        return DARK_ON_COLOR;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        bgPaint.setColor(bgColor());
        canvas.drawRect(0, 0, w, h, bgPaint);

        if (stops == null || r5517 == null || r651 == null) return;

        float marginX = w * 0.042f;
        float rightEdge = w - marginX;
        float cornerR = isFlapMode() ? 18f : 28f;

        // 1. Header
        drawHeader(canvas, w, h, marginX, rightEdge);

        // 2. Central Corridor Map Card
        float mapTop = h * 0.175f;
        float mapBottom = h * 0.515f;
        RectF mapCard = new RectF(marginX, mapTop, rightEdge, mapBottom);
        cardPaint.setColor(cardBg());
        canvas.drawRoundRect(mapCard, cornerR, cornerR, cardPaint);
        drawCorridorMap(canvas, mapCard, w, h);

        // 3. Two Route Arrival Cards
        float cardTop = h * 0.548f;
        float cardBottom = h * 0.935f;
        float gap = w * 0.022f;
        float halfW = (rightEdge - marginX - gap) / 2f;
        if (isFlapMode()) {
            drawFlapRouteCard(canvas, r5517, marginX, cardTop, marginX + halfW, cardBottom, h);
            drawFlapRouteCard(canvas, r651, marginX + halfW + gap, cardTop, rightEdge, cardBottom, h);
        } else {
            drawRouteCard(canvas, r5517, marginX, cardTop, marginX + halfW, cardBottom, h);
            drawRouteCard(canvas, r651, marginX + halfW + gap, cardTop, rightEdge, cardBottom, h);
        }

        // 4. Arrival threshold edge glow
        drawEdgeGlow(canvas, w, h);
    }

    private void drawHeader(Canvas canvas, int w, int h, float left, float right) {
        String stopName = "정류장";
        String arsId = BusApiClient.TARGET_ARS_ID;
        String directionText = "";
        for (int i = 0; i < stops.size(); i++) {
            if (stops.get(i).isTarget) {
                stopName = stops.get(i).name;
                arsId = stops.get(i).arsId;
                if (i + 1 < stops.size()) {
                    directionText = stops.get(i + 1).name + " 방면";
                }
                break;
            }
        }

        // Stop Name
        textPaint.setTypeface(tfBold);
        textPaint.setFontFeatureSettings(null);
        textPaint.setLetterSpacing(-0.02f);
        textPaint.setColor(textPrimary());
        textPaint.setTextSize(h * 0.047f);
        float titleY = h * 0.092f;
        canvas.drawText(stopName, left, titleY, textPaint);
        float nameW = textPaint.measureText(stopName);
        textPaint.setLetterSpacing(0f);

        // Stop arsId pill / flap
        textPaint.setTypeface(tfSemiBold);
        textPaint.setFontFeatureSettings("tnum");
        textPaint.setTextSize(h * 0.021f);
        float idW = textPaint.measureText(arsId);
        float pillLeft = left + nameW + 18f;
        float pillH = h * 0.036f;
        float pillTop = titleY - pillH + 5f;
        RectF idPill = new RectF(pillLeft, pillTop, pillLeft + idW + 26f, pillTop + pillH);
        if (isFlapMode()) {
            flapRenderer.drawFlap(canvas, "ars_id", arsId, idPill,
                    FLAP_TILE_TOP, FLAP_TILE_BOT, FLAP_TEXT_SECONDARY, h * 0.021f, tfSemiBold, 8f, null);
        } else {
            badgePaint.setColor(isLightMode() ? 0xFFC4C6C0 : 0xFF1F2838);
            canvas.drawRoundRect(idPill, pillH / 2f, pillH / 2f, badgePaint);
            textPaint.setColor(textSecondary());
            Paint.FontMetrics fmId = textPaint.getFontMetrics();
            canvas.drawText(arsId, idPill.left + 13f, idPill.centerY() - (fmId.ascent + fmId.descent) / 2f, textPaint);
        }

        // Sub-header: Direction + Schedule
        float subY = h * 0.138f;
        float curX = left;
        textPaint.setFontFeatureSettings(null);
        if (!directionText.isEmpty()) {
            textPaint.setTypeface(tfMedium);
            textPaint.setColor(textSecondary());
            textPaint.setTextSize(h * 0.024f);
            canvas.drawText(directionText, curX, subY, textPaint);
            curX += textPaint.measureText(directionText) + 18f;

            badgePaint.setColor(textMuted());
            canvas.drawCircle(curX, subY - h * 0.008f, 3f, badgePaint);
            curX += 18f;
        }

        String schedStr = String.format(Locale.KOREA, "자동 %02d:%02d – %02d:%02d",
                WakeScheduler.TARGET_HOUR, WakeScheduler.TARGET_MINUTE,
                WakeScheduler.SHUTDOWN_HOUR, WakeScheduler.SHUTDOWN_MINUTE);
        textPaint.setTypeface(tfRegular);
        textPaint.setFontFeatureSettings("tnum");
        textPaint.setColor(textMuted());
        textPaint.setTextSize(h * 0.023f);
        canvas.drawText(schedStr, curX, subY, textPaint);

        // Right side: Refresh Progress Ring + Live Clock
        float ringR = h * 0.020f;
        float ringCx = right - ringR - 2f;
        float ringCy = h * 0.088f;
        RectF ringOval = new RectF(ringCx - ringR, ringCy - ringR, ringCx + ringR, ringCy + ringR);
        ringPaint.setStrokeWidth(4.5f);
        ringPaint.setColor(isLightMode() ? 0xFFB8BBB3 : (isFlapMode() ? 0xFF282B32 : 0xFF253146));
        canvas.drawOval(ringOval, ringPaint);
        ringPaint.setColor(accentColor());
        canvas.drawArc(ringOval, -90f, 360f * pollProgress, false, ringPaint);

        Date now = new Date();
        float clockRight = ringCx - ringR - 22f;

        if (isFlapMode()) {
            // 6 mechanical split-flap tiles: [H][H] : [M][M] : [S][S]
            String digits = hmsCompactFmt.format(now);
            float tileW = 40f;
            float tileH = 60f;
            float tileGap = 5f;
            float colonW = 14f;
            float totalW = tileW * 6f + tileGap * 3f + colonW * 2f;
            float cx = clockRight - totalW;
            float topY = ringCy - tileH / 2f;

            for (int i = 0; i < 6; i++) {
                RectF r = new RectF(cx, topY, cx + tileW, topY + tileH);
                int tCol = (i >= 4) ? FLAP_TEXT_SECONDARY : FLAP_TEXT_IVORY;
                flapRenderer.drawFlap(canvas, "clk_" + i, String.valueOf(digits.charAt(i)), r,
                        FLAP_TILE_TOP, FLAP_TILE_BOT, tCol, h * 0.036f, tfBold, 8f, null);
                cx += tileW;
                if (i == 1 || i == 3) {
                    badgePaint.setColor(FLAP_TEXT_MUTED);
                    canvas.drawCircle(cx + colonW / 2f, topY + tileH * 0.34f, 2.5f, badgePaint);
                    canvas.drawCircle(cx + colonW / 2f, topY + tileH * 0.66f, 2.5f, badgePaint);
                    cx += colonW;
                } else if (i < 5) {
                    cx += tileGap;
                }
            }
        } else {
            String hmStr = hmFmt.format(now);
            String secStr = secFmt.format(now);

            textPaint.setFontFeatureSettings("tnum");
            textPaint.setTypeface(tfMedium);
            textPaint.setTextSize(h * 0.033f);
            float secW = textPaint.measureText(secStr);
            textPaint.setColor(textMuted());
            float clockY = h * 0.104f;
            canvas.drawText(secStr, clockRight - secW, clockY - 2f, textPaint);

            textPaint.setTypeface(tfBold);
            textPaint.setLetterSpacing(-0.02f);
            textPaint.setTextSize(h * 0.056f);
            float hmW = textPaint.measureText(hmStr);
            textPaint.setColor(textPrimary());
            canvas.drawText(hmStr, clockRight - secW - hmW - 3f, clockY, textPaint);
            textPaint.setLetterSpacing(0f);
            textPaint.setFontFeatureSettings(null);
        }
    }

    private void drawCorridorMap(Canvas canvas, RectF card, int w, int h) {
        int n = stops.size();
        if (n < 2) return;

        float startX = card.left + card.width() * 0.055f;
        float endX = card.right - card.width() * 0.055f;
        float lineY = card.top + card.height() * 0.50f;
        float branchOffset = card.height() * 0.215f;
        float topY = lineY - branchOffset;
        float botY = lineY + branchOffset;

        int mergeIdx = BusApiClient.dynamicMergeIndex;
        boolean hasBranch = mergeIdx > 0 && mergeIdx < n;
        float trunkStartX = hasBranch ? stopX(mergeIdx, startX, endX, n) : startX;

        // Main shared trunk
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setColor(isLightMode() ? LIGHT_TRUNK : (isFlapMode() ? FLAP_TRUNK : DARK_TRUNK));
        linePaint.setStrokeWidth(8.5f);
        canvas.drawLine(trunkStartX, lineY, endX, lineY, linePaint);

        // Branch paths
        if (hasBranch) {
            float branchOriginX = stopX(mergeIdx - 1, startX, endX, n);
            Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG);
            bp.setStyle(Paint.Style.STROKE);
            bp.setStrokeCap(Paint.Cap.ROUND);
            bp.setStrokeWidth(6.5f);

            Path topPath = new Path();
            topPath.moveTo(startX, topY);
            topPath.lineTo(branchOriginX, topY);
            topPath.cubicTo(branchOriginX + (trunkStartX - branchOriginX) * 0.55f, topY,
                    trunkStartX - (trunkStartX - branchOriginX) * 0.35f, lineY,
                    trunkStartX, lineY);
            bp.setColor(isLightMode() ? 0xCC1F8A4C : 0xBB2EB86B);
            canvas.drawPath(topPath, bp);

            Path botPath = new Path();
            botPath.moveTo(startX, botY);
            botPath.lineTo(branchOriginX, botY);
            botPath.cubicTo(branchOriginX + (trunkStartX - branchOriginX) * 0.55f, botY,
                    trunkStartX - (trunkStartX - branchOriginX) * 0.35f, lineY,
                    trunkStartX, lineY);
            bp.setColor(isLightMode() ? 0xCC2557E5 : 0xBB4B83FF);
            canvas.drawPath(botPath, bp);

            List<BusModels.StopNode> b2 = BusApiClient.branch2Stops;
            for (int k = 0; k < b2.size() && k < mergeIdx; k++) {
                float bx = stopX(k, startX, endX, n);
                drawStopDot(canvas, bx, botY, isLightMode() ? ROUTE_651_COLOR : 0xFF60A5FA);

                textPaint.setTypeface(tfMedium);
                textPaint.setColor(isLightMode() ? 0xFF1E40AF : 0xFF93C5FD);
                textPaint.setTextSize(h * 0.0195f);
                drawWrappedStopLabel(canvas, b2.get(k).name, bx, botY + h * 0.034f, h * 0.023f, false);
            }
        }

        for (int i = 0; i < n; i++) {
            float sx = stopX(i, startX, endX, n);
            boolean onTopBranch = hasBranch && i < mergeIdx;
            float sy = onTopBranch ? topY : lineY;
            BusModels.StopNode node = stops.get(i);

            if (node.isTarget) {
                float phase = (System.currentTimeMillis() % 2200L) / 2200f;
                float eased = 1f - (1f - phase) * (1f - phase) * (1f - phase);
                float pulseR = 12f + eased * 24f;
                int pulseAlpha = (int) ((1f - phase) * (isLightMode() ? 140f : 165f));
                pulsePaint.setStrokeWidth(3.2f * (1f - phase * 0.5f));
                pulsePaint.setColor((pulseAlpha << 24) | (targetColor() & 0x00FFFFFF));
                canvas.drawCircle(sx, sy, pulseR, pulsePaint);

                badgePaint.setColor(cardBg());
                canvas.drawCircle(sx, sy, 15f, badgePaint);
                badgePaint.setColor(targetColor());
                canvas.drawCircle(sx, sy, 12f, badgePaint);
                badgePaint.setColor(cardBg());
                canvas.drawCircle(sx, sy, 4.5f, badgePaint);
            } else {
                int dotColor = onTopBranch
                        ? (isLightMode() ? ROUTE_5517_COLOR : 0xFF34D399)
                        : (isLightMode() ? 0xFF64748B : 0xFF7B8AA0);
                drawStopDot(canvas, sx, sy, dotColor);
            }

            textPaint.setTypeface(node.isTarget ? tfBold : tfMedium);
            textPaint.setColor(node.isTarget ? targetColor()
                    : (onTopBranch ? (isLightMode() ? 0xFF166534 : 0xFF6EE7B7) : textSecondary()));
            textPaint.setTextSize(h * (node.isTarget ? 0.0215f : 0.0195f));
            float lineStep = h * 0.0235f;

            if (onTopBranch) {
                drawWrappedStopLabel(canvas, node.name, sx, sy - h * 0.024f, lineStep, true);
            } else {
                drawWrappedStopLabel(canvas, node.name, sx, lineY + h * 0.100f, lineStep, false);
            }
        }

        drawBusMarkers(canvas, r5517, true, startX, endX, topY, botY, lineY, mergeIdx, hasBranch, n, h);
        drawBusMarkers(canvas, r651, false, startX, endX, topY, botY, lineY, mergeIdx, hasBranch, n, h);
    }

    private void drawStopDot(Canvas canvas, float cx, float cy, int color) {
        badgePaint.setColor(cardBg());
        canvas.drawCircle(cx, cy, 10.5f, badgePaint);
        badgePaint.setColor(color);
        canvas.drawCircle(cx, cy, 7.5f, badgePaint);
    }

    private float stopX(int idx, float startX, float endX, int n) {
        return startX + (endX - startX) * (idx / (float) (n - 1));
    }

    private void drawBusMarkers(Canvas canvas, BusModels.RouteArrival route, boolean is5517,
                                float startX, float endX, float topY, float botY, float lineY,
                                int mergeIdx, boolean hasBranch, int n, int h) {
        List<Float> sorted = new ArrayList<>(route.busPositions);
        Collections.sort(sorted);
        float badgeW = 96f;
        float badgeH = 44f;

        for (Float posObj : sorted) {
            float pos = posObj;
            if (n < 2 || pos < 0f || pos > n - 1) continue;
            float bx = startX + (endX - startX) * (pos / (float) (n - 1));

            float by;
            boolean pointerDown;
            if (hasBranch && pos < mergeIdx - 0.15f) {
                if (is5517) {
                    by = topY + 34f;
                    pointerDown = false;
                } else {
                    by = botY - 34f;
                    pointerDown = true;
                }
            } else {
                if (is5517) {
                    by = lineY - 40f;
                    pointerDown = true;
                } else {
                    by = lineY + 40f;
                    pointerDown = false;
                }
            }

            Bitmap bmp = getOrCreateBadgeBitmap(is5517, pointerDown, h);
            RectF dst = new RectF(bx - badgeW / 2f, by - badgeH / 2f, bx + badgeW / 2f, by + badgeH / 2f);
            canvas.drawBitmap(bmp, null, dst, bitmapPaint);
        }
    }

    private Bitmap getOrCreateBadgeBitmap(boolean is5517, boolean pointerDown, int h) {
        if (cachedBadgeH != h || cachedTheme != themeMode || badge5517Up == null) {
            cachedBadgeH = h;
            cachedTheme = themeMode;
            String name1 = (r5517 != null && r5517.routeName != null) ? r5517.routeName : "R1";
            String name2 = (r651 != null && r651.routeName != null) ? r651.routeName : "R2";
            badge5517Up = createBadgeBitmap(name1, ROUTE_5517_COLOR, h, false);
            badge5517Down = createBadgeBitmap(name1, ROUTE_5517_COLOR, h, true);
            badge651Up = createBadgeBitmap(name2, ROUTE_651_COLOR, h, false);
            badge651Down = createBadgeBitmap(name2, ROUTE_651_COLOR, h, true);
        }
        if (is5517) return pointerDown ? badge5517Down : badge5517Up;
        return pointerDown ? badge651Down : badge651Up;
    }

    private Bitmap createBadgeBitmap(String name, int colorHex, int h, boolean pointerDown) {
        int bw = 192;
        int bh = 88;
        Bitmap bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        bmp.setHasMipMap(true);
        Canvas c = new Canvas(bmp);

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(colorHex);

        float bodyTop = pointerDown ? 6f : 18f;
        float bodyBot = pointerDown ? (bh - 18f) : (bh - 6f);
        RectF body = new RectF(8f, bodyTop, bw - 8f, bodyBot);
        float cr = isFlapMode() ? 12f : 20f;
        c.drawRoundRect(body, cr, cr, p);

        Path tri = new Path();
        float cx = bw / 2f;
        if (pointerDown) {
            tri.moveTo(cx - 11f, bodyBot - 2f);
            tri.lineTo(cx + 11f, bodyBot - 2f);
            tri.lineTo(cx, bh - 4f);
        } else {
            tri.moveTo(cx - 11f, bodyTop + 2f);
            tri.lineTo(cx + 11f, bodyTop + 2f);
            tri.lineTo(cx, 4f);
        }
        tri.close();
        c.drawPath(tri, p);

        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        tp.setSubpixelText(true);
        tp.setLinearText(true);
        tp.setColor(onColorText());
        tp.setTypeface(tfBold);
        tp.setFontFeatureSettings("tnum");
        tp.setTextSize(h * 0.040f);
        float tw = tp.measureText(name);
        Paint.FontMetrics fm = tp.getFontMetrics();
        float ty = body.centerY() - (fm.ascent + fm.descent) / 2f;
        c.drawText(name, (bw - tw) / 2f, ty, tp);

        if (isFlapMode()) {
            p.setColor(0x55000000);
            c.drawRect(body.left, body.centerY() - 1.5f, body.right, body.centerY() + 1.5f, p);
        }
        return bmp;
    }

    /** Dedicated Solari Split-Flap departure board route card */
    private void drawFlapRouteCard(Canvas canvas, BusModels.RouteArrival route,
                                   float left, float top, float right, float bottom, int h) {
        RectF rect = new RectF(left, top, right, bottom);
        cardPaint.setColor(FLAP_CARD);
        canvas.drawRoundRect(rect, 18f, 18f, cardPaint);

        float padX = 34f;
        float topRowY = top + 30f;
        float badgeH = 54f;
        String keyPrefix = "r" + route.routeName + "_";

        // Route number as a colored mechanical split-flap tile
        int routeTop = route.colorHex;
        int routeBot = darken(route.colorHex, 0.84f);
        RectF badge = new RectF(left + padX, topRowY, left + padX + 128f, topRowY + badgeH);
        flapRenderer.drawFlap(canvas, keyPrefix + "num", route.routeName, badge,
                routeTop, routeBot, FLAP_TEXT_IVORY, h * 0.035f, tfBold, 10f, null);

        // Vehicle plate & low-floor info
        if (route.plateNo1 != null && !route.plateNo1.isEmpty()) {
            textPaint.setTypeface(tfMedium);
            textPaint.setFontFeatureSettings(null);
            textPaint.setColor(FLAP_TEXT_SECONDARY);
            textPaint.setTextSize(h * 0.022f);
            String vehInfo = route.plateNo1 + (route.isLowFloor ? "  ·  저상" : "  ·  일반");
            Paint.FontMetrics fmV = textPaint.getFontMetrics();
            canvas.drawText(vehInfo, badge.right + 18f,
                    badge.centerY() - (fmV.ascent + fmV.descent) / 2f, textPaint);
        }

        // Congestion flap on top-right
        if (route.congestion != null && !route.congestion.isEmpty()) {
            int cColor = "혼잡".equals(route.congestion) ? 0xFFE56345
                    : ("여유".equals(route.congestion) ? 0xFF34C77B : 0xFFE5A93C);
            RectF cRect = new RectF(right - padX - 96f, topRowY + 5f, right - padX, topRowY + badgeH - 5f);
            flapRenderer.drawFlap(canvas, keyPrefix + "cong", route.congestion, cRect,
                    FLAP_TILE_TOP, FLAP_TILE_BOT, cColor, h * 0.023f, tfBold, 8f, null);
        }

        // Hero Split-Flap ETA Tiles
        boolean urgent = route.etaSeconds >= 0 && route.etaSeconds <= 120;
        int etaTextColor = urgent ? FLAP_URGENT : FLAP_TEXT_IVORY;
        float flapTop = top + (bottom - top) * 0.34f;
        float flapH = 122f;
        float flapW = 80f;
        float flapGap = 10f;
        float curX = left + padX;

        if (route.etaSeconds < 0) {
            RectF r = new RectF(curX, flapTop, curX + 340f, flapTop + flapH);
            flapRenderer.drawFlap(canvas, keyPrefix + "none", "정보 없음", r,
                    FLAP_TILE_TOP, FLAP_TILE_BOT, FLAP_TEXT_MUTED, h * 0.048f, tfBold, 12f, null);
        } else if (route.etaSeconds == 0) {
            RectF r = new RectF(curX, flapTop, curX + 260f, flapTop + flapH);
            flapRenderer.drawFlap(canvas, keyPrefix + "soon", "곧 도착", r,
                    FLAP_TILE_TOP, FLAP_TILE_BOT, FLAP_URGENT, h * 0.056f, tfBold, 12f, flipListener);
        } else {
            int m = route.etaSeconds / 60;
            int s = route.etaSeconds % 60;

            if (m > 0) {
                String mStr = String.valueOf(m);
                for (int i = 0; i < mStr.length(); i++) {
                    RectF r = new RectF(curX, flapTop, curX + flapW, flapTop + flapH);
                    flapRenderer.drawFlap(canvas, keyPrefix + "m" + i, String.valueOf(mStr.charAt(i)), r,
                            FLAP_TILE_TOP, FLAP_TILE_BOT, etaTextColor, h * 0.078f, tfBold, 12f, flipListener);
                    curX += flapW + flapGap;
                }
                textPaint.setTypeface(tfSemiBold);
                textPaint.setColor(FLAP_TEXT_SECONDARY);
                textPaint.setTextSize(h * 0.032f);
                canvas.drawText("분", curX + 2f, flapTop + flapH - 16f, textPaint);
                curX += textPaint.measureText("분") + 20f;
            }

            String sStr = String.format(Locale.KOREA, "%02d", s);
            for (int i = 0; i < 2; i++) {
                RectF r = new RectF(curX, flapTop, curX + flapW, flapTop + flapH);
                flapRenderer.drawFlap(canvas, keyPrefix + "s" + i, String.valueOf(sStr.charAt(i)), r,
                        FLAP_TILE_TOP, FLAP_TILE_BOT, etaTextColor, h * 0.078f, tfBold, 12f, flipListener);
                curX += flapW + flapGap;
            }
            textPaint.setTypeface(tfSemiBold);
            textPaint.setColor(FLAP_TEXT_SECONDARY);
            textPaint.setTextSize(h * 0.032f);
            canvas.drawText("초", curX + 2f, flapTop + flapH - 16f, textPaint);
        }

        // Right-aligned Stops-Away Mini Flap
        if (route.stopsAway >= 0) {
            if (route.stopsAway == 0) {
                RectF sr = new RectF(right - padX - 164f, flapTop + flapH - 54f, right - padX, flapTop + flapH);
                flapRenderer.drawFlap(canvas, keyPrefix + "stops0", "전 정류장 출발", sr,
                        FLAP_TILE_TOP, FLAP_TILE_BOT, FLAP_URGENT, h * 0.022f, tfSemiBold, 8f, null);
            } else {
                textPaint.setTypeface(tfMedium);
                textPaint.setColor(FLAP_TEXT_SECONDARY);
                textPaint.setTextSize(h * 0.024f);
                String unit = "정거장 전";
                float uw = textPaint.measureText(unit);
                float baseY = flapTop + flapH - 16f;
                canvas.drawText(unit, right - padX - uw, baseY, textPaint);

                float numW = 48f;
                float numH = 54f;
                RectF nr = new RectF(right - padX - uw - numW - 10f, flapTop + flapH - numH,
                        right - padX - uw - 10f, flapTop + flapH);
                flapRenderer.drawFlap(canvas, keyPrefix + "stops", String.valueOf(route.stopsAway), nr,
                        FLAP_TILE_TOP, FLAP_TILE_BOT, urgent ? FLAP_URGENT : FLAP_TEXT_IVORY,
                        h * 0.030f, tfBold, 8f, null);
            }
        }

        // Footer bar (Next bus)
        float footerH = 58f;
        RectF footer = new RectF(left + padX, bottom - 26f - footerH, right - padX, bottom - 26f);
        badgePaint.setColor(FLAP_SUB_SURFACE);
        canvas.drawRoundRect(footer, 12f, 12f, badgePaint);

        if (route.errorMsg != null && !route.errorMsg.isEmpty()) {
            textPaint.setTypeface(tfSemiBold);
            textPaint.setColor(FLAP_URGENT);
            textPaint.setTextSize(h * 0.023f);
            Paint.FontMetrics fmE = textPaint.getFontMetrics();
            canvas.drawText("⚠  " + route.errorMsg, footer.left + 20f,
                    footer.centerY() - (fmE.ascent + fmE.descent) / 2f, textPaint);
        } else {
            textPaint.setTypeface(tfMedium);
            textPaint.setColor(FLAP_TEXT_MUTED);
            textPaint.setTextSize(h * 0.022f);
            String nextLabel = "다음 버스";
            Paint.FontMetrics fmN = textPaint.getFontMetrics();
            canvas.drawText(nextLabel, footer.left + 20f,
                    footer.centerY() - (fmN.ascent + fmN.descent) / 2f, textPaint);
            float nlW = textPaint.measureText(nextLabel);

            String nextEta = formatCompactEta(route.secondEtaSeconds);
            RectF nextFlap = new RectF(footer.left + 20f + nlW + 16f, footer.top + 9f,
                    footer.left + 20f + nlW + 16f + 148f, footer.bottom - 9f);
            flapRenderer.drawFlap(canvas, keyPrefix + "next", nextEta, nextFlap,
                    FLAP_TILE_TOP, FLAP_TILE_BOT, FLAP_TEXT_IVORY, h * 0.023f, tfSemiBold, 7f, null);

            if (route.secondCongestion != null && !route.secondCongestion.isEmpty()) {
                int c2 = "혼잡".equals(route.secondCongestion) ? 0xFFE56345
                        : ("여유".equals(route.secondCongestion) ? 0xFF34C77B : 0xFFE5A93C);
                RectF c2Rect = new RectF(footer.right - 88f, footer.top + 10f, footer.right - 12f, footer.bottom - 10f);
                flapRenderer.drawFlap(canvas, keyPrefix + "cong2", route.secondCongestion, c2Rect,
                        FLAP_TILE_TOP, FLAP_TILE_BOT, c2, h * 0.020f, tfSemiBold, 6f, null);
            }
        }
    }

    private int darken(int color, float factor) {
        int a = (color >>> 24) & 0xFF;
        int r = (int) (((color >>> 16) & 0xFF) * factor);
        int g = (int) (((color >>> 8) & 0xFF) * factor);
        int b = (int) ((color & 0xFF) * factor);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private void drawRouteCard(Canvas canvas, BusModels.RouteArrival route,
                               float left, float top, float right, float bottom, int h) {
        RectF rect = new RectF(left, top, right, bottom);
        cardPaint.setColor(cardBg());
        canvas.drawRoundRect(rect, 28f, 28f, cardPaint);

        float padX = 36f;
        float topRowY = top + 34f;
        float badgeH = 54f;

        textPaint.setTypeface(tfBold);
        textPaint.setFontFeatureSettings("tnum");
        textPaint.setTextSize(h * 0.035f);
        float rnW = textPaint.measureText(route.routeName);
        float badgeW = Math.max(120f, rnW + 44f);
        RectF badge = new RectF(left + padX, topRowY, left + padX + badgeW, topRowY + badgeH);
        badgePaint.setColor(route.colorHex);
        canvas.drawRoundRect(badge, 15f, 15f, badgePaint);

        textPaint.setColor(onColorText());
        Paint.FontMetrics fmRn = textPaint.getFontMetrics();
        canvas.drawText(route.routeName, badge.centerX() - rnW / 2f,
                badge.centerY() - (fmRn.ascent + fmRn.descent) / 2f, textPaint);

        textPaint.setFontFeatureSettings(null);
        if (route.plateNo1 != null && !route.plateNo1.isEmpty()) {
            textPaint.setTypeface(tfMedium);
            textPaint.setColor(textSecondary());
            textPaint.setTextSize(h * 0.022f);
            String vehInfo = route.plateNo1 + (route.isLowFloor ? "  ·  저상" : "  ·  일반");
            Paint.FontMetrics fmV = textPaint.getFontMetrics();
            canvas.drawText(vehInfo, badge.right + 18f,
                    badge.centerY() - (fmV.ascent + fmV.descent) / 2f, textPaint);
        }

        if (route.congestion != null && !route.congestion.isEmpty()) {
            drawCongestionPill(canvas, route.congestion, right - padX, badge.centerY(), h * 0.023f, true);
        }

        float etaBaseline = top + (bottom - top) * 0.62f;
        boolean urgent = route.etaSeconds >= 0 && route.etaSeconds <= 120;
        int etaColor = urgent ? urgentColor() : textPrimary();

        drawStyledEta(canvas, route.etaSeconds, left + padX, etaBaseline, etaColor, h);

        if (route.stopsAway >= 0) {
            String stopsStr = (route.stopsAway == 0) ? "전 정류장 출발" : (route.stopsAway + "정거장 전");
            textPaint.setTypeface(tfSemiBold);
            textPaint.setFontFeatureSettings("tnum");
            textPaint.setTextSize(h * 0.024f);
            float sw = textPaint.measureText(stopsStr);
            float pH = 44f;
            float pW = sw + 32f;
            float pTop = etaBaseline - pH - 4f;
            RectF stopPill = new RectF(right - padX - pW, pTop, right - padX, pTop + pH);
            badgePaint.setColor(urgent
                    ? (isLightMode() ? 0x1FCC2929 : 0x26EF6464)
                    : subSurface());
            canvas.drawRoundRect(stopPill, pH / 2f, pH / 2f, badgePaint);
            textPaint.setColor(urgent ? urgentColor() : textSecondary());
            Paint.FontMetrics fmS = textPaint.getFontMetrics();
            canvas.drawText(stopsStr, stopPill.centerX() - sw / 2f,
                    stopPill.centerY() - (fmS.ascent + fmS.descent) / 2f, textPaint);
            textPaint.setFontFeatureSettings(null);
        }

        float footerH = 60f;
        RectF footer = new RectF(left + padX, bottom - 28f - footerH, right - padX, bottom - 28f);
        badgePaint.setColor(subSurface());
        canvas.drawRoundRect(footer, 16f, 16f, badgePaint);

        if (route.errorMsg != null && !route.errorMsg.isEmpty()) {
            textPaint.setTypeface(tfSemiBold);
            textPaint.setColor(urgentColor());
            textPaint.setTextSize(h * 0.023f);
            Paint.FontMetrics fmE = textPaint.getFontMetrics();
            canvas.drawText("⚠  " + route.errorMsg, footer.left + 20f,
                    footer.centerY() - (fmE.ascent + fmE.descent) / 2f, textPaint);
        } else {
            textPaint.setTypeface(tfMedium);
            textPaint.setColor(textMuted());
            textPaint.setTextSize(h * 0.023f);
            String nextLabel = "다음 버스";
            Paint.FontMetrics fmN = textPaint.getFontMetrics();
            float fy = footer.centerY() - (fmN.ascent + fmN.descent) / 2f;
            canvas.drawText(nextLabel, footer.left + 22f, fy, textPaint);
            float nlW = textPaint.measureText(nextLabel);

            textPaint.setTypeface(tfSemiBold);
            textPaint.setFontFeatureSettings("tnum");
            textPaint.setColor(textPrimary());
            textPaint.setTextSize(h * 0.026f);
            String nextEta = formatCompactEta(route.secondEtaSeconds);
            Paint.FontMetrics fmNE = textPaint.getFontMetrics();
            canvas.drawText(nextEta, footer.left + 22f + nlW + 18f,
                    footer.centerY() - (fmNE.ascent + fmNE.descent) / 2f, textPaint);
            textPaint.setFontFeatureSettings(null);

            if (route.secondCongestion != null && !route.secondCongestion.isEmpty()) {
                drawCongestionPill(canvas, route.secondCongestion, footer.right - 16f, footer.centerY(), h * 0.020f, false);
            }
        }
    }

    private void drawStyledEta(Canvas canvas, int sec, float x, float baseline, int color, int h) {
        if (sec < 0) {
            textPaint.setTypeface(tfBold);
            textPaint.setColor(textMuted());
            textPaint.setTextSize(h * 0.085f);
            canvas.drawText("운행 정보 없음", x, baseline, textPaint);
            return;
        }
        if (sec == 0) {
            textPaint.setTypeface(tfBold);
            textPaint.setColor(color);
            textPaint.setTextSize(h * 0.092f);
            canvas.drawText("곧 도착", x, baseline, textPaint);
            return;
        }

        int m = sec / 60;
        int s = sec % 60;
        float numSize = h * 0.106f;
        float unitSize = h * 0.048f;
        float curX = x;

        textPaint.setFontFeatureSettings("tnum");
        if (m > 0) {
            textPaint.setTypeface(tfBold);
            textPaint.setLetterSpacing(-0.03f);
            textPaint.setColor(color);
            textPaint.setTextSize(numSize);
            String mStr = String.valueOf(m);
            canvas.drawText(mStr, curX, baseline, textPaint);
            curX += textPaint.measureText(mStr) + 4f;

            textPaint.setLetterSpacing(0f);
            textPaint.setTypeface(tfMedium);
            textPaint.setColor(textSecondary());
            textPaint.setTextSize(unitSize);
            canvas.drawText("분", curX, baseline - 2f, textPaint);
            curX += textPaint.measureText("분") + 16f;
        }

        textPaint.setTypeface(tfBold);
        textPaint.setLetterSpacing(-0.03f);
        textPaint.setColor(color);
        textPaint.setTextSize(numSize);
        String sStr = (m > 0) ? String.format(Locale.KOREA, "%02d", s) : String.valueOf(s);
        canvas.drawText(sStr, curX, baseline, textPaint);
        curX += textPaint.measureText(sStr) + 4f;

        textPaint.setLetterSpacing(0f);
        textPaint.setTypeface(tfMedium);
        textPaint.setColor(textSecondary());
        textPaint.setTextSize(unitSize);
        canvas.drawText("초", curX, baseline - 2f, textPaint);
        textPaint.setFontFeatureSettings(null);
    }

    private void drawCongestionPill(Canvas canvas, String label, float rightEdge, float centerY, float textSize, boolean large) {
        int baseColor = "혼잡".equals(label) ? (isLightMode() ? 0xFFCC2929 : 0xFFEF5350)
                : ("여유".equals(label) ? (isLightMode() ? 0xFF15803D : 0xFF34D399)
                : (isLightMode() ? 0xFFB45309 : 0xFFFBBF24));
        int bgColor = (isLightMode() ? 0x1E000000 : 0x26000000) | (baseColor & 0x00FFFFFF);

        textPaint.setTypeface(tfSemiBold);
        textPaint.setTextSize(textSize);
        float tw = textPaint.measureText(label);
        float dotR = large ? 5f : 4f;
        float padH = large ? 18f : 14f;
        float pillH = large ? 42f : 34f;
        float pillW = padH + dotR * 2f + 9f + tw + padH;

        RectF pill = new RectF(rightEdge - pillW, centerY - pillH / 2f, rightEdge, centerY + pillH / 2f);
        badgePaint.setColor(bgColor);
        canvas.drawRoundRect(pill, pillH / 2f, pillH / 2f, badgePaint);

        badgePaint.setColor(baseColor);
        canvas.drawCircle(pill.left + padH + dotR, centerY, dotR, badgePaint);

        textPaint.setColor(baseColor);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        canvas.drawText(label, pill.left + padH + dotR * 2f + 9f,
                centerY - (fm.ascent + fm.descent) / 2f, textPaint);
    }

    private void drawEdgeGlow(Canvas canvas, int w, int h) {
        if (glowProgress >= 0f && glowProgress <= 1f) {
            int alpha = (int) (Math.sin(glowProgress * Math.PI) * 85f);
            if (alpha > 0) {
                int glowEdge = (alpha << 24) | flashColor;
                int glowClear = flashColor;
                float band = Math.min(w, h) * 0.14f;
                Paint glowPaint = new Paint();

                glowPaint.setShader(new LinearGradient(0, 0, 0, band, glowEdge, glowClear, Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, w, band, glowPaint);

                glowPaint.setShader(new LinearGradient(0, h, 0, h - band, glowEdge, glowClear, Shader.TileMode.CLAMP));
                canvas.drawRect(0, h - band, w, h, glowPaint);

                glowPaint.setShader(new LinearGradient(0, 0, band, 0, glowEdge, glowClear, Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, band, h, glowPaint);

                glowPaint.setShader(new LinearGradient(w, 0, w - band, 0, glowEdge, glowClear, Shader.TileMode.CLAMP));
                canvas.drawRect(w - band, 0, w, h, glowPaint);
            }
            glowProgress += 0.014f;
            if (glowProgress > 1f) {
                glowProgress = -1f;
            } else {
                postInvalidateDelayed(30L);
            }
        }
    }

    private void drawWrappedStopLabel(Canvas canvas, String name, float cx, float anchorY, float lineStep, boolean anchorBottom) {
        String s = name.replace("아파트", "").trim();
        if (s.length() <= 6) {
            float nw = textPaint.measureText(s);
            canvas.drawText(s, cx - nw / 2f, anchorY, textPaint);
            return;
        }
        int split = findBestSplit(s);
        String line1 = s.substring(0, split).trim();
        String line2 = s.substring(split).trim();
        float w1 = textPaint.measureText(line1);
        float w2 = textPaint.measureText(line2);
        float y1 = anchorBottom ? (anchorY - lineStep) : anchorY;
        float y2 = y1 + lineStep;
        canvas.drawText(line1, cx - w1 / 2f, y1, textPaint);
        canvas.drawText(line2, cx - w2 / 2f, y2, textPaint);
    }

    private int findBestSplit(String s) {
        int dot = s.indexOf('.');
        if (dot > 1 && dot <= 7) return dot + 1;
        int midDot = s.indexOf('·');
        if (midDot > 1 && midDot <= 7) return midDot + 1;
        String[] markers = {"역", "입구", "사거리", "타운", "중학교", "고교", "시장"};
        for (String m : markers) {
            int idx = s.indexOf(m);
            if (idx >= 3 && idx <= s.length() - 2) {
                return m.equals("역") ? idx + 1 : idx;
            }
        }
        return (s.length() + 1) / 2;
    }

    private String formatCompactEta(int sec) {
        if (sec < 0) return "정보 없음";
        if (sec == 0) return "곧 도착";
        int m = sec / 60;
        int s = sec % 60;
        if (m == 0) return s + "초";
        return String.format(Locale.KOREA, "%d분 %02d초", m, s);
    }
}
