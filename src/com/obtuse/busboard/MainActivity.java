package com.obtuse.busboard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final String PREFS_NAME = "busboard_prefs";

    private BusBoardView boardView;
    private Button themeBtn;
    private Button settingsBtn;
    private FrameLayout rootLayout;
    private View dimBackdrop;
    private LinearLayout settingsDrawer;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private Typeface tfRegular;
    private Typeface tfMedium;
    private Typeface tfSemiBold;
    private Typeface tfBold;

    private List<BusModels.StopNode> stops;
    private BusModels.RouteArrival r5517;
    private BusModels.RouteArrival r651;
    private int pollCounter = 0;
    private long lastPollTimeMs = System.currentTimeMillis();
    private long lastFrameTimeMs = System.currentTimeMillis();
    private int lastAlert5517 = Integer.MAX_VALUE;
    private int lastAlert651 = Integer.MAX_VALUE;
    private int savedThemeMode = BusBoardView.THEME_LIGHT;
    private boolean alertSoundEnabled = true;
    private boolean flapSoundEnabled = true;

    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            r5517.tickOneSecond();
            r651.tickOneSecond();
            checkThresholds();

            pollCounter++;
            if (pollCounter >= 10) {
                pollCounter = 0;
                refreshFromApi();
            }
            handler.postDelayed(this, 1000L);
        }
    };

    private final Runnable frameRunnable = new Runnable() {
        @Override
        public void run() {
            long now = System.currentTimeMillis();
            float dt = Math.min(0.1f, (now - lastFrameTimeMs) / 1000f);
            lastFrameTimeMs = now;

            r5517.advanceFrame(dt);
            r651.advanceFrame(dt);
            float progress = Math.min(1f, (now - lastPollTimeMs) / 10000f);
            boardView.updateData(stops, r5517, r651, progress);

            handler.postDelayed(this, 16L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        Fonts.init(this);
        tfRegular = Fonts.regular(this);
        tfMedium = Fonts.medium(this);
        tfSemiBold = Fonts.semiBold(this);
        tfBold = Fonts.bold(this);

        loadPrefs();
        stops = new ArrayList<>();
        r5517 = new BusModels.RouteArrival("Route 1", BusBoardView.ROUTE_5517_COLOR);
        r651 = new BusModels.RouteArrival("Route 2", BusBoardView.ROUTE_651_COLOR);

        rootLayout = new FrameLayout(this);
        boardView = new BusBoardView(this);
        boardView.setThemeMode(savedThemeMode);
        boardView.setOnFlapFlipListener(() -> {
            if (flapSoundEnabled) {
                ChimePlayer.playFlapClick();
            }
        });
        boardView.setFocusable(true);
        boardView.setFocusableInTouchMode(true);
        rootLayout.addView(boardView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout topControls = new LinearLayout(this);
        topControls.setOrientation(LinearLayout.HORIZONTAL);
        topControls.setGravity(Gravity.CENTER_VERTICAL);

        themeBtn = createTopPillButton("", 0);
        syncThemeButtonLabel();
        themeBtn.setOnClickListener(v -> {
            int nextMode = boardView.cycleTheme();
            savedThemeMode = nextMode;
            savePrefs();
            syncThemeButtonLabel();
            updateButtonStyles();
            if (nextMode == BusBoardView.THEME_FLAP && flapSoundEnabled) {
                ChimePlayer.playFlapCascade();
            }
        });

        settingsBtn = createTopPillButton("설정", R.drawable.ic_settings);
        settingsBtn.setOnClickListener(v -> showSettingsDialog());

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(8, 0, 8, 0);
        topControls.addView(themeBtn, lp);
        topControls.addView(settingsBtn, lp);

        FrameLayout.LayoutParams ctrlLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        ctrlLp.gravity = Gravity.TOP | Gravity.END;
        ctrlLp.setMargins(0, 52, 456, 0);
        rootLayout.addView(topControls, ctrlLp);

        setContentView(rootLayout);
        boardView.requestFocus();
        updateButtonStyles();

        WakeScheduler.scheduleNextWeekdayWakeup(this);
        refreshFromApi();
    }

    private Button createTopPillButton(String label, int iconRes) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setTextSize(14f);
        btn.setTypeface(tfSemiBold);
        btn.setAllCaps(false);
        btn.setFocusable(true);
        btn.setFocusableInTouchMode(false);
        btn.setStateListAnimator(null);
        btn.setElevation(0f);
        btn.setMinHeight(0);
        btn.setMinimumHeight(0);
        btn.setMinWidth(0);
        btn.setMinimumWidth(0);
        btn.setPadding(24, 14, 28, 14);
        btn.setCompoundDrawablePadding(10);
        if (iconRes != 0) {
            setButtonIcon(btn, iconRes);
        }
        btn.setOnFocusChangeListener((v, hasFocus) -> applyTopButtonBg((Button) v, hasFocus));
        return btn;
    }

    private void setButtonIcon(Button btn, int iconRes) {
        Drawable d = getDrawable(iconRes);
        if (d != null) {
            d = d.mutate();
            btn.setCompoundDrawablesWithIntrinsicBounds(d, null, null, null);
        }
    }

    private void syncThemeButtonLabel() {
        int mode = (boardView != null) ? boardView.getThemeMode() : savedThemeMode;
        if (mode == BusBoardView.THEME_LIGHT) {
            themeBtn.setText("다크");
            setButtonIcon(themeBtn, R.drawable.ic_dark_mode);
        } else if (mode == BusBoardView.THEME_DARK) {
            themeBtn.setText("플랩");
            setButtonIcon(themeBtn, R.drawable.ic_flap_mode);
        } else {
            themeBtn.setText("라이트");
            setButtonIcon(themeBtn, R.drawable.ic_light_mode);
        }
    }

    private void updateButtonStyles() {
        applyTopButtonBg(themeBtn, themeBtn.hasFocus());
        applyTopButtonBg(settingsBtn, settingsBtn.hasFocus());
    }

    private void applyTopButtonBg(Button btn, boolean hasFocus) {
        boolean light = boardView != null && boardView.isLightMode();
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(999f);
        int textColor;
        if (hasFocus) {
            // Clean solid inversion with zero clashing border stroke
            gd.setColor(light ? 0xFF1C222D : 0xFFE0E4EC);
            textColor = light ? 0xFFE2E4E0 : 0xFF10151F;
        } else {
            gd.setColor(light ? 0xFFDCDED9 : 0xFF1B2332);
            textColor = light ? 0xFF2A313D : 0xFFC5CEE0;
        }
        btn.setTextColor(textColor);
        Drawable[] drawables = btn.getCompoundDrawables();
        if (drawables[0] != null) {
            drawables[0].setTint(textColor);
        }
        btn.setBackground(gd);
    }

    private void showSettingsDialog() {
        if (settingsDrawer != null) {
            closeSettingsDrawer();
            return;
        }
        final boolean light = boardView != null && boardView.isLightMode();

        dimBackdrop = new View(this);
        dimBackdrop.setBackgroundColor(light ? 0x70000000 : 0xA0000000);
        dimBackdrop.setOnClickListener(v -> closeSettingsDrawer());
        rootLayout.addView(dimBackdrop, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        settingsDrawer = new LinearLayout(this);
        settingsDrawer.setOrientation(LinearLayout.VERTICAL);
        settingsDrawer.setPadding(34, 30, 34, 24);

        GradientDrawable drawerBg = new GradientDrawable();
        drawerBg.setCornerRadius(28f);
        drawerBg.setColor(light ? 0xFFE2E4E0 : 0xFF151B26);
        settingsDrawer.setBackground(drawerBg);

        // Header Row: Title + Compact Done Button
        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(6, 0, 0, 18);

        TextView title = new TextView(this);
        title.setText("설정");
        title.setTextSize(22f);
        title.setTypeface(tfBold);
        title.setTextColor(light ? 0xFF151922 : 0xFFE0E4EC);
        headerRow.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Button doneBtn = createTopPillButton("완료", 0);
        doneBtn.setPadding(28, 10, 28, 10);
        doneBtn.setOnClickListener(v -> closeSettingsDrawer());
        applyTopButtonBg(doneBtn, false);
        headerRow.addView(doneBtn);
        settingsDrawer.addView(headerRow);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        settingsDrawer.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        // === Section 1: Schedule ===
        addSectionHeader(content, "자동 기상 · 종료 스케줄", light, 0);

        ScheduleTimelineView timeline = new ScheduleTimelineView(this);
        timeline.setSchedule(WakeScheduler.TARGET_HOUR, WakeScheduler.TARGET_MINUTE,
                WakeScheduler.SHUTDOWN_HOUR, WakeScheduler.SHUTDOWN_MINUTE, light);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 158);
        tlp.setMargins(0, 2, 0, 10);
        content.addView(timeline, tlp);

        Runnable syncSchedule = () -> {
            timeline.setSchedule(WakeScheduler.TARGET_HOUR, WakeScheduler.TARGET_MINUTE,
                    WakeScheduler.SHUTDOWN_HOUR, WakeScheduler.SHUTDOWN_MINUTE, light);
            savePrefs();
            WakeScheduler.scheduleNextWeekdayWakeup(this);
            boardView.invalidate();
        };

        View startRow = addTimeRow(content, "자동 켜짐", true, light, syncSchedule);
        addTimeRow(content, "자동 꺼짐", false, light, syncSchedule);

        // Day-of-week chips (Sun..Sat)
        LinearLayout daysRow = new LinearLayout(this);
        daysRow.setOrientation(LinearLayout.HORIZONTAL);
        daysRow.setGravity(Gravity.CENTER);
        daysRow.setPadding(0, 10, 0, 10);
        String[] dayNames = {"일", "월", "화", "수", "목", "금", "토"};
        for (int idx = 0; idx < 7; idx++) {
            final int dayIdx = idx;
            TextView dBtn = new TextView(this);
            dBtn.setText(dayNames[dayIdx]);
            dBtn.setTextSize(14f);
            dBtn.setTypeface(tfSemiBold);
            dBtn.setGravity(Gravity.CENTER);
            dBtn.setFocusable(true);
            dBtn.setFocusableInTouchMode(false);
            Runnable styleDay = () -> {
                boolean active = WakeScheduler.ACTIVE_DAYS[dayIdx];
                boolean foc = dBtn.hasFocus();
                GradientDrawable gd = new GradientDrawable();
                gd.setShape(GradientDrawable.OVAL);
                if (foc) {
                    gd.setColor(light ? 0xFF1C222D : 0xFFE0E4EC);
                    dBtn.setTextColor(light ? 0xFFE2E4E0 : 0xFF10151F);
                } else if (active) {
                    gd.setColor(light ? 0xFF1E50D8 : 0xFF60A5FA);
                    dBtn.setTextColor(light ? 0xFFE2E4E0 : 0xFF0A192F);
                } else {
                    gd.setColor(light ? 0xFFD5D7D2 : 0xFF202838);
                    dBtn.setTextColor(light ? 0xFF5A6270 : 0xFF7D8B9F);
                }
                dBtn.setBackground(gd);
            };
            styleDay.run();
            dBtn.setOnFocusChangeListener((v, f) -> styleDay.run());
            dBtn.setOnClickListener(v -> {
                WakeScheduler.ACTIVE_DAYS[dayIdx] = !WakeScheduler.ACTIVE_DAYS[dayIdx];
                styleDay.run();
                savePrefs();
                WakeScheduler.scheduleNextWeekdayWakeup(this);
            });
            LinearLayout.LayoutParams dlpDay = new LinearLayout.LayoutParams(62, 62);
            dlpDay.setMargins(7, 0, 7, 0);
            daysRow.addView(dBtn, dlpDay);
        }
        content.addView(daysRow);

        addToggleRow(content, "공휴일 제외", WakeScheduler.SKIP_HOLIDAYS, light, checked -> {
            WakeScheduler.SKIP_HOLIDAYS = checked;
            savePrefs();
        });

        addToggleRow(content, "도착 알림음", alertSoundEnabled, light, checked -> {
            alertSoundEnabled = checked;
            savePrefs();
            if (checked) {
                ChimePlayer.playArrivalChime(false);
            }
        });

        addToggleRow(content, "플랩 효과음", flapSoundEnabled, light, checked -> {
            flapSoundEnabled = checked;
            savePrefs();
            if (checked) {
                ChimePlayer.playFlapCascade();
            }
        });

        addThemeSelectorRow(content, light);

        // === Section 2: Stop & Routes ===
        addSectionHeader(content, "정류장 · 노선", light, 18);

        addSettingValueRow(content, "정류장 번호 (arsId)", BusApiClient.TARGET_ARS_ID, light, val -> {
            BusApiClient.TARGET_ARS_ID = val;
            savePrefs();
            stops.clear();
            refreshFromApi();
        });
        addSettingValueRow(content, "노선 1 ID", BusApiClient.ROUTE_ID_5517, light, val -> {
            BusApiClient.ROUTE_ID_5517 = val;
            savePrefs();
            stops.clear();
            refreshFromApi();
        });
        addSettingValueRow(content, "노선 2 ID", BusApiClient.ROUTE_ID_651, light, val -> {
            BusApiClient.ROUTE_ID_651 = val;
            savePrefs();
            stops.clear();
            refreshFromApi();
        });
        addStepperRow(content, "앞뒤 정거장 수", BusApiClient.CORRIDOR_RADIUS, 1, 5, light, val -> {
            BusApiClient.CORRIDOR_RADIUS = val;
            savePrefs();
            stops.clear();
            refreshFromApi();
        });

        TextView hint = new TextView(this);
        hint.setText("◀▶ 값 조절   ·   OK 정밀 편집   ·   BACK 닫기");
        hint.setTextSize(12f);
        hint.setTypeface(tfRegular);
        hint.setGravity(Gravity.CENTER);
        hint.setTextColor(light ? 0xFF6B7380 : 0xFF6B7990);
        hint.setPadding(0, 14, 0, 2);
        settingsDrawer.addView(hint);

        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(
                620, FrameLayout.LayoutParams.MATCH_PARENT);
        dlp.gravity = Gravity.END;
        dlp.setMargins(0, 24, 24, 24);

        boardView.setFocusable(false);
        themeBtn.setFocusable(false);
        settingsBtn.setFocusable(false);
        rootLayout.addView(settingsDrawer, dlp);
        startRow.requestFocus();
    }

    private void addSectionHeader(LinearLayout parent, String text, boolean light, int topMargin) {
        TextView sec = new TextView(this);
        sec.setText(text);
        sec.setTextSize(13f);
        sec.setTypeface(tfSemiBold);
        sec.setTextColor(light ? 0xFF525A66 : 0xFF8E9BB0);
        sec.setPadding(8, topMargin, 8, 8);
        parent.addView(sec);
    }

    private interface StringConsumer { void accept(String val); }
    private interface BoolConsumer { void accept(boolean val); }
    private interface IntConsumer { void accept(int val); }

    private void applyCardRowStyle(View row, boolean focused, boolean light) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(16f);
        // Flat, borderless, crisp single-tone focus
        if (focused) {
            d.setColor(light ? 0xFF1C222D : 0xFFE0E4EC);
        } else {
            d.setColor(light ? 0xFFD5D7D2 : 0xFF1F2736);
        }
        row.setBackground(d);
    }

    private View addTimeRow(LinearLayout parent, String label, boolean isStart, boolean light, Runnable onChanged) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(24, 16, 24, 16);
        row.setFocusable(true);
        row.setFocusableInTouchMode(false);

        TextView tvLabel = new TextView(this);
        tvLabel.setText(label);
        tvLabel.setTextSize(15f);
        tvLabel.setTypeface(tfMedium);
        row.addView(tvLabel, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvVal = new TextView(this);
        tvVal.setTextSize(16f);
        tvVal.setTypeface(tfSemiBold);
        tvVal.setFontFeatureSettings("tnum");
        row.addView(tvVal);

        Runnable restyle = () -> {
            boolean f = row.hasFocus();
            int hh = isStart ? WakeScheduler.TARGET_HOUR : WakeScheduler.SHUTDOWN_HOUR;
            int mm = isStart ? WakeScheduler.TARGET_MINUTE : WakeScheduler.SHUTDOWN_MINUTE;
            applyCardRowStyle(row, f, light);
            int primary = f ? (light ? 0xFFE2E4E0 : 0xFF10151F) : (light ? 0xFF151922 : 0xFFE0E4EC);
            int valCol = f ? primary : (light ? 0xFF1E50D8 : 0xFF60A5FA);
            tvLabel.setTextColor(primary);
            tvVal.setText(String.format(Locale.KOREA, "◀   %02d:%02d   ▶", hh, mm));
            tvVal.setTextColor(valCol);
        };
        restyle.run();
        row.setOnFocusChangeListener((v, f) -> restyle.run());
        row.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                int delta = 0;
                if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) delta = -5;
                else if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) delta = 5;
                if (delta != 0) {
                    if (isStart) {
                        int tot = (WakeScheduler.TARGET_HOUR * 60 + WakeScheduler.TARGET_MINUTE + delta + 1440) % 1440;
                        WakeScheduler.TARGET_HOUR = tot / 60;
                        WakeScheduler.TARGET_MINUTE = tot % 60;
                    } else {
                        int tot = (WakeScheduler.SHUTDOWN_HOUR * 60 + WakeScheduler.SHUTDOWN_MINUTE + delta + 1440) % 1440;
                        WakeScheduler.SHUTDOWN_HOUR = tot / 60;
                        WakeScheduler.SHUTDOWN_MINUTE = tot % 60;
                    }
                    restyle.run();
                    onChanged.run();
                    return true;
                }
            }
            return false;
        });
        row.setOnClickListener(v -> showPrecisionTimeDialog(label, isStart, () -> {
            restyle.run();
            onChanged.run();
        }));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 5, 0, 5);
        parent.addView(row, lp);
        return row;
    }

    private void showPrecisionTimeDialog(String title, boolean isStart, Runnable onSaved) {
        final int[] hVal = {isStart ? WakeScheduler.TARGET_HOUR : WakeScheduler.SHUTDOWN_HOUR};
        final int[] mVal = {isStart ? WakeScheduler.TARGET_MINUTE : WakeScheduler.SHUTDOWN_MINUTE};

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(36, 28, 36, 12);

        TextView preview = new TextView(this);
        preview.setTextSize(34f);
        preview.setTypeface(tfBold);
        preview.setFontFeatureSettings("tnum");
        preview.setGravity(Gravity.CENTER);
        preview.setPadding(0, 4, 0, 20);
        box.addView(preview);

        Runnable refreshPreview = () -> preview.setText(String.format(Locale.KOREA, "%02d : %02d", hVal[0], mVal[0]));
        refreshPreview.run();

        addDialogStepper(box, "시 (00–23)", () -> String.format(Locale.KOREA, "%02d시", hVal[0]), delta -> {
            hVal[0] = (hVal[0] + delta + 24) % 24;
            refreshPreview.run();
        });
        addDialogStepper(box, "분 (00–59)", () -> String.format(Locale.KOREA, "%02d분", mVal[0]), delta -> {
            mVal[0] = (mVal[0] + delta + 60) % 60;
            refreshPreview.run();
        });

        new AlertDialog.Builder(this)
                .setTitle(title + " 시간 설정 (◀▶ 조절)")
                .setView(box)
                .setPositiveButton("적용", (d, w) -> {
                    if (isStart) {
                        WakeScheduler.TARGET_HOUR = hVal[0];
                        WakeScheduler.TARGET_MINUTE = mVal[0];
                    } else {
                        WakeScheduler.SHUTDOWN_HOUR = hVal[0];
                        WakeScheduler.SHUTDOWN_MINUTE = mVal[0];
                    }
                    onSaved.run();
                })
                .setNegativeButton("취소", null)
                .show();
    }

    private interface StringSupplier { String get(); }

    private void addDialogStepper(LinearLayout parent, String label, StringSupplier valueText, IntConsumer onDelta) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(20, 16, 20, 16);
        row.setFocusable(true);
        row.setFocusableInTouchMode(false);

        TextView tvL = new TextView(this);
        tvL.setText(label);
        tvL.setTextSize(15f);
        tvL.setTypeface(tfMedium);
        row.addView(tvL, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvV = new TextView(this);
        tvV.setTextSize(17f);
        tvV.setTypeface(tfBold);
        tvV.setFontFeatureSettings("tnum");
        row.addView(tvV);

        Runnable restyle = () -> {
            boolean f = row.hasFocus();
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(14f);
            gd.setColor(f ? 0xFF1E50D8 : 0x22808080);
            row.setBackground(gd);
            tvL.setTextColor(f ? 0xFFE2E4E0 : 0xFF94A3B8);
            tvV.setText("◀   " + valueText.get() + "   ▶");
            tvV.setTextColor(f ? 0xFFE2E4E0 : 0xFF60A5FA);
        };
        restyle.run();
        row.setOnFocusChangeListener((v, f) -> restyle.run());
        row.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                    onDelta.accept(-1);
                    restyle.run();
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    onDelta.accept(1);
                    restyle.run();
                    return true;
                }
            }
            return false;
        });

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 6, 0, 6);
        parent.addView(row, lp);
    }

    private void addSettingValueRow(LinearLayout parent, String label, String currentVal, boolean light, StringConsumer onSave) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(24, 16, 24, 16);
        row.setFocusable(true);
        row.setFocusableInTouchMode(false);

        TextView tvLabel = new TextView(this);
        tvLabel.setText(label);
        tvLabel.setTextSize(15f);
        tvLabel.setTypeface(tfMedium);
        row.addView(tvLabel, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvVal = new TextView(this);
        tvVal.setText(currentVal);
        tvVal.setTextSize(15f);
        tvVal.setTypeface(tfMedium);
        tvVal.setFontFeatureSettings("tnum");
        row.addView(tvVal);

        Runnable restyle = () -> {
            boolean f = row.hasFocus();
            applyCardRowStyle(row, f, light);
            tvLabel.setTextColor(f ? (light ? 0xFFE2E4E0 : 0xFF10151F) : (light ? 0xFF151922 : 0xFFE0E4EC));
            tvVal.setTextColor(f ? (light ? 0xFFB8C0CC : 0xFF475569) : (light ? 0xFF525A66 : 0xFF8E9BB0));
        };
        restyle.run();
        row.setOnFocusChangeListener((v, f) -> restyle.run());
        row.setOnClickListener(v -> {
            EditText et = new EditText(this);
            et.setText(tvVal.getText());
            et.setInputType(InputType.TYPE_CLASS_NUMBER);
            et.setSingleLine(true);
            et.setSelection(et.getText().length());
            new AlertDialog.Builder(this)
                    .setTitle(label)
                    .setView(et)
                    .setPositiveButton("확인", (d, w) -> {
                        String nv = et.getText().toString().trim();
                        if (!nv.isEmpty()) {
                            tvVal.setText(nv);
                            onSave.accept(nv);
                        }
                    })
                    .setNegativeButton("취소", null)
                    .show();
        });

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 5, 0, 5);
        parent.addView(row, lp);
    }

    private void addToggleRow(LinearLayout parent, String label, boolean initial, boolean light, BoolConsumer onToggle) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(24, 15, 24, 15);
        row.setFocusable(true);
        row.setFocusableInTouchMode(false);

        TextView tvLabel = new TextView(this);
        tvLabel.setText(label);
        tvLabel.setTextSize(15f);
        tvLabel.setTypeface(tfMedium);
        row.addView(tvLabel, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        FrameLayout switchTrack = new FrameLayout(this);
        int trackW = 84;
        int trackH = 44;
        int thumbSz = 32;
        switchTrack.setPadding(6, 6, 6, 6);
        View thumb = new View(this);
        switchTrack.addView(thumb, new FrameLayout.LayoutParams(thumbSz, thumbSz));
        row.addView(switchTrack, new LinearLayout.LayoutParams(trackW, trackH));

        final boolean[] state = {initial};
        Runnable restyle = () -> {
            boolean f = row.hasFocus();
            boolean on = state[0];
            applyCardRowStyle(row, f, light);
            tvLabel.setTextColor(f ? (light ? 0xFFE2E4E0 : 0xFF10151F) : (light ? 0xFF151922 : 0xFFE0E4EC));

            GradientDrawable trackBg = new GradientDrawable();
            trackBg.setCornerRadius(trackH / 2f);
            trackBg.setColor(on ? (light ? 0xFF1E50D8 : 0xFF60A5FA) : (light ? 0xFFB2B5AD : 0xFF3A465C));
            switchTrack.setBackground(trackBg);

            GradientDrawable thumbBg = new GradientDrawable();
            thumbBg.setShape(GradientDrawable.OVAL);
            thumbBg.setColor(on ? (light ? 0xFFE2E4E0 : 0xFF0A192F) : (light ? 0xFFE2E4E0 : 0xFFD0D6E2));
            thumb.setBackground(thumbBg);

            FrameLayout.LayoutParams tlp = (FrameLayout.LayoutParams) thumb.getLayoutParams();
            tlp.gravity = on ? (Gravity.END | Gravity.CENTER_VERTICAL) : (Gravity.START | Gravity.CENTER_VERTICAL);
            thumb.setLayoutParams(tlp);
        };
        restyle.run();
        row.setOnFocusChangeListener((v, f) -> restyle.run());
        row.setOnClickListener(v -> {
            state[0] = !state[0];
            restyle.run();
            onToggle.accept(state[0]);
        });

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 5, 0, 5);
        parent.addView(row, lp);
    }

    private void addThemeSelectorRow(LinearLayout parent, boolean light) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(24, 16, 24, 16);
        row.setFocusable(true);
        row.setFocusableInTouchMode(false);

        TextView tvLabel = new TextView(this);
        tvLabel.setText("테마");
        tvLabel.setTextSize(15f);
        tvLabel.setTypeface(tfMedium);
        row.addView(tvLabel, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvVal = new TextView(this);
        tvVal.setTextSize(15f);
        tvVal.setTypeface(tfSemiBold);
        row.addView(tvVal);

        final String[] names = {"라이트", "다크", "플랩"};
        Runnable restyle = () -> {
            boolean f = row.hasFocus();
            applyCardRowStyle(row, f, light);
            int primary = f ? (light ? 0xFFE2E4E0 : 0xFF10151F) : (light ? 0xFF151922 : 0xFFE0E4EC);
            tvLabel.setTextColor(primary);
            tvVal.setText("◀   " + names[savedThemeMode] + "   ▶");
            tvVal.setTextColor(f ? primary : (light ? 0xFF1E50D8 : 0xFF60A5FA));
        };
        restyle.run();
        row.setOnFocusChangeListener((v, f) -> restyle.run());
        row.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                int delta = 0;
                if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) delta = -1;
                else if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) delta = 1;
                if (delta != 0) {
                    savedThemeMode = (savedThemeMode + delta + 3) % 3;
                    boardView.setThemeMode(savedThemeMode);
                    savePrefs();
                    syncThemeButtonLabel();
                    updateButtonStyles();
                    restyle.run();
                    if (savedThemeMode == BusBoardView.THEME_FLAP && flapSoundEnabled) {
                        ChimePlayer.playFlapCascade();
                    }
                    return true;
                }
            }
            return false;
        });
        row.setOnClickListener(v -> {
            savedThemeMode = (savedThemeMode + 1) % 3;
            boardView.setThemeMode(savedThemeMode);
            savePrefs();
            syncThemeButtonLabel();
            updateButtonStyles();
            restyle.run();
            if (savedThemeMode == BusBoardView.THEME_FLAP && flapSoundEnabled) {
                ChimePlayer.playFlapCascade();
            }
        });

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 5, 0, 5);
        parent.addView(row, lp);
    }

    private void addStepperRow(LinearLayout parent, String label, int initial, int min, int max, boolean light, IntConsumer onChange) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(24, 16, 24, 16);
        row.setFocusable(true);
        row.setFocusableInTouchMode(false);

        TextView tvLabel = new TextView(this);
        tvLabel.setText(label);
        tvLabel.setTextSize(15f);
        tvLabel.setTypeface(tfMedium);
        row.addView(tvLabel, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvVal = new TextView(this);
        final int[] val = {initial};
        tvVal.setTextSize(15f);
        tvVal.setTypeface(tfSemiBold);
        tvVal.setFontFeatureSettings("tnum");
        row.addView(tvVal);

        Runnable restyle = () -> {
            boolean f = row.hasFocus();
            applyCardRowStyle(row, f, light);
            int primary = f ? (light ? 0xFFE2E4E0 : 0xFF10151F) : (light ? 0xFF151922 : 0xFFE0E4EC);
            tvLabel.setTextColor(primary);
            tvVal.setText("◀   " + val[0] + "개   ▶");
            tvVal.setTextColor(f ? primary : (light ? 0xFF1E50D8 : 0xFF60A5FA));
        };
        restyle.run();
        row.setOnFocusChangeListener((v, f) -> restyle.run());
        row.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && val[0] > min) {
                    val[0]--;
                    restyle.run();
                    onChange.accept(val[0]);
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && val[0] < max) {
                    val[0]++;
                    restyle.run();
                    onChange.accept(val[0]);
                    return true;
                }
            }
            return false;
        });

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 5, 0, 5);
        parent.addView(row, lp);
    }

    private void closeSettingsDrawer() {
        if (settingsDrawer != null) {
            if (dimBackdrop != null) {
                rootLayout.removeView(dimBackdrop);
                dimBackdrop = null;
            }
            rootLayout.removeView(settingsDrawer);
            settingsDrawer = null;
            themeBtn.setFocusable(true);
            settingsBtn.setFocusable(true);
            boardView.setFocusable(true);
            boardView.requestFocus();
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && settingsDrawer != null) {
            closeSettingsDrawer();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN && settingsDrawer == null
                && (themeBtn.hasFocus() || settingsBtn.hasFocus())) {
            boardView.requestFocus();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP && settingsDrawer == null
                && !themeBtn.hasFocus() && !settingsBtn.hasFocus()) {
            settingsBtn.requestFocus();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private void loadPrefs() {
        SharedPreferences p = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        if (p.contains("themeMode")) {
            savedThemeMode = p.getInt("themeMode", BusBoardView.THEME_LIGHT);
        } else {
            savedThemeMode = p.getBoolean("lightMode", true) ? BusBoardView.THEME_LIGHT : BusBoardView.THEME_DARK;
        }
        alertSoundEnabled = p.getBoolean("alertSound", true);
        flapSoundEnabled = p.getBoolean("flapSound", true);
        BusApiClient.TARGET_ARS_ID = p.getString("arsId", BusApiClient.TARGET_ARS_ID);
        BusApiClient.ROUTE_ID_5517 = p.getString("route1", BusApiClient.ROUTE_ID_5517);
        BusApiClient.ROUTE_ID_651 = p.getString("route2", BusApiClient.ROUTE_ID_651);
        BusApiClient.CORRIDOR_RADIUS = p.getInt("radius", BusApiClient.CORRIDOR_RADIUS);
        WakeScheduler.TARGET_HOUR = p.getInt("wakeH", WakeScheduler.TARGET_HOUR);
        WakeScheduler.TARGET_MINUTE = p.getInt("wakeM", WakeScheduler.TARGET_MINUTE);
        WakeScheduler.SHUTDOWN_HOUR = p.getInt("sleepH", WakeScheduler.SHUTDOWN_HOUR);
        WakeScheduler.SHUTDOWN_MINUTE = p.getInt("sleepM", WakeScheduler.SHUTDOWN_MINUTE);
        for (int i = 0; i < 7; i++) {
            WakeScheduler.ACTIVE_DAYS[i] = p.getBoolean("day_" + i, WakeScheduler.ACTIVE_DAYS[i]);
        }
        WakeScheduler.SKIP_HOLIDAYS = p.getBoolean("skipHolidays", WakeScheduler.SKIP_HOLIDAYS);
    }

    private void savePrefs() {
        SharedPreferences.Editor ed = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                .putInt("themeMode", savedThemeMode)
                .putBoolean("alertSound", alertSoundEnabled)
                .putBoolean("flapSound", flapSoundEnabled)
                .putString("arsId", BusApiClient.TARGET_ARS_ID)
                .putString("route1", BusApiClient.ROUTE_ID_5517)
                .putString("route2", BusApiClient.ROUTE_ID_651)
                .putInt("radius", BusApiClient.CORRIDOR_RADIUS)
                .putInt("wakeH", WakeScheduler.TARGET_HOUR)
                .putInt("wakeM", WakeScheduler.TARGET_MINUTE)
                .putInt("sleepH", WakeScheduler.SHUTDOWN_HOUR)
                .putInt("sleepM", WakeScheduler.SHUTDOWN_MINUTE)
                .putBoolean("skipHolidays", WakeScheduler.SKIP_HOLIDAYS);
        for (int i = 0; i < 7; i++) {
            ed.putBoolean("day_" + i, WakeScheduler.ACTIVE_DAYS[i]);
        }
        ed.apply();
    }

    @Override
    protected void onResume() {
        super.onResume();
        lastFrameTimeMs = System.currentTimeMillis();
        handler.removeCallbacks(tickRunnable);
        handler.removeCallbacks(frameRunnable);
        handler.post(tickRunnable);
        handler.post(frameRunnable);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tickRunnable);
        handler.removeCallbacks(frameRunnable);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }

    private void checkThresholds() {
        lastAlert5517 = checkRouteThreshold(r5517, lastAlert5517);
        lastAlert651 = checkRouteThreshold(r651, lastAlert651);
    }

    private int checkRouteThreshold(BusModels.RouteArrival route, int lastThreshold) {
        int eta = route.etaSeconds;
        if (eta <= 0) return Integer.MAX_VALUE;
        int[] thresholds = {300, 180, 120};
        for (int t : thresholds) {
            if (eta <= t && lastThreshold > t) {
                boardView.triggerFlash(route.colorHex);
                if (alertSoundEnabled) {
                    ChimePlayer.playArrivalChime(t <= 120);
                }
                return t;
            }
        }
        return lastThreshold;
    }

    private void refreshFromApi() {
        lastPollTimeMs = System.currentTimeMillis();
        executor.execute(() -> {
            BusApiClient.fetchArrivals(stops, r5517, r651);
            handler.post(() -> boardView.updateData(stops, r5517, r651, 0f));
        });
    }
}
