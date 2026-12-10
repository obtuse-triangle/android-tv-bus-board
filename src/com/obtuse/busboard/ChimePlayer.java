package com.obtuse.busboard;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

import java.util.Random;

/**
 * Synthesizes warm acoustic sounds via AudioTrack PCM:
 * - Soft marimba/bell chime for bus arrival alerts
 * - Tactile Solari/Vestaboard split-flap mechanical click sounds
 */
public final class ChimePlayer {
    private static final int SAMPLE_RATE = 44100;
    private static volatile short[] cachedFlapClick;
    private static volatile short[] cachedFlapCascade;

    private ChimePlayer() {}

    /** Soft 2-note ascending chime (C5 -> E5) for 5m/3m alerts, or 3-note (C5 -> E5 -> G5) for <=2m urgent alert. */
    public static void playArrivalChime(boolean urgent) {
        final double[] notes = urgent
                ? new double[]{523.25, 659.25, 783.99}
                : new double[]{523.25, 659.25};
        new Thread(() -> playNotes(notes, urgent ? 0.13 : 0.15, 0.42), "ChimePlayer").start();
    }

    /** Single gentle mechanical split-flap "clack" when a digit flips. */
    public static void playFlapClick() {
        short[] pcm = getOrBuildFlapClick();
        new Thread(() -> playPcm(pcm), "FlapClick").start();
    }

    /** Short cascade of mechanical flips ("clack-clack-clack") when entering Flap theme or updating data. */
    public static void playFlapCascade() {
        short[] pcm = getOrBuildFlapCascade();
        new Thread(() -> playPcm(pcm), "FlapCascade").start();
    }

    private static short[] getOrBuildFlapClick() {
        if (cachedFlapClick != null) return cachedFlapClick;
        int len = (int) (0.048 * SAMPLE_RATE); // 48ms crisp tactile clack
        double[] buf = new double[len];
        addSingleClack(buf, 0, 0.28, 42);
        cachedFlapClick = toPcm16(buf);
        return cachedFlapClick;
    }

    private static short[] getOrBuildFlapCascade() {
        if (cachedFlapCascade != null) return cachedFlapCascade;
        int len = (int) (0.34 * SAMPLE_RATE);
        double[] buf = new double[len];
        int[] offsetsMs = {0, 48, 92, 140, 195, 245};
        double[] gains = {0.26, 0.30, 0.24, 0.32, 0.22, 0.18};
        for (int i = 0; i < offsetsMs.length; i++) {
            addSingleClack(buf, (int) (offsetsMs[i] * SAMPLE_RATE / 1000.0), gains[i], 100 + i * 37);
        }
        cachedFlapCascade = toPcm16(buf);
        return cachedFlapCascade;
    }

    /**
     * Synthesizes a realistic Solari split-flap leaf landing:
     * low-mid plastic/cardboard body thump + filtered transient snap + micro settle bounce.
     */
    private static void addSingleClack(double[] buf, int startIdx, double gain, int seed) {
        Random rng = new Random(seed);
        int dur = (int) (0.042 * SAMPLE_RATE);
        double lp = 0.0;
        double hpPrev = 0.0;
        double hpOut = 0.0;
        int bounceOffset = (int) (0.0095 * SAMPLE_RATE); // 9.5ms micro-bounce

        for (int i = 0; i < dur && (startIdx + i) < buf.length; i++) {
            double t = i / (double) SAMPLE_RATE;

            // Band-shaped noise transient (warm plastic leaf slap, ~1.4kHz)
            double white = rng.nextDouble() * 2.0 - 1.0;
            lp += 0.28 * (white - lp);
            hpOut = 0.78 * (hpOut + lp - hpPrev);
            hpPrev = lp;
            double snapEnv = Math.exp(-t * 280.0);

            // Warm hollow housing resonance (~240Hz + ~520Hz)
            double bodyEnv = Math.exp(-t * 145.0);
            double body = 0.55 * Math.sin(2.0 * Math.PI * 240.0 * t)
                    + 0.30 * Math.sin(2.0 * Math.PI * 520.0 * t);

            double sample = (hpOut * snapEnv * 0.72 + body * bodyEnv * 0.42) * gain;
            buf[startIdx + i] += sample;

            // Subtle secondary landing bounce
            if (i >= bounceOffset) {
                double tb = (i - bounceOffset) / (double) SAMPLE_RATE;
                double bEnv = Math.exp(-tb * 240.0);
                double bounce = (hpOut * 0.5 + Math.sin(2.0 * Math.PI * 310.0 * tb) * 0.35) * bEnv * gain * 0.36;
                buf[startIdx + i] += bounce;
            }
        }
    }

    private static void playNotes(double[] freqs, double stepSec, double tailSec) {
        double totalSec = (freqs.length - 1) * stepSec + tailSec;
        int totalSamples = (int) (totalSec * SAMPLE_RATE);
        double[] mix = new double[totalSamples];

        for (int n = 0; n < freqs.length; n++) {
            int startIdx = (int) (n * stepSec * SAMPLE_RATE);
            double f = freqs[n];
            int noteSamples = (int) (tailSec * SAMPLE_RATE);
            for (int i = 0; i < noteSamples && (startIdx + i) < totalSamples; i++) {
                double t = i / (double) SAMPLE_RATE;
                double attack = Math.min(1.0, t / 0.006);
                double decay = Math.exp(-t * 7.2);
                double env = attack * decay;
                double wave = 0.72 * Math.sin(2.0 * Math.PI * f * t)
                        + 0.20 * Math.sin(2.0 * Math.PI * (f * 2.0) * t) * Math.exp(-t * 11.0)
                        + 0.08 * Math.sin(2.0 * Math.PI * (f * 3.0) * t) * Math.exp(-t * 16.0);
                mix[startIdx + i] += wave * env * 0.45;
            }
        }
        playPcm(toPcm16(mix));
    }

    private static short[] toPcm16(double[] mix) {
        short[] pcm = new short[mix.length];
        for (int i = 0; i < mix.length; i++) {
            double s = Math.max(-0.95, Math.min(0.95, mix[i]));
            pcm[i] = (short) (s * Short.MAX_VALUE);
        }
        return pcm;
    }

    private static void playPcm(short[] pcm) {
        try {
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            AudioFormat format = new AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build();

            int bufBytes = pcm.length * 2;
            AudioTrack track = new AudioTrack(attrs, format, bufBytes, AudioTrack.MODE_STATIC, 0);
            track.write(pcm, 0, pcm.length);
            track.play();
            long durMs = (long) ((pcm.length * 1000.0) / SAMPLE_RATE) + 40L;
            Thread.sleep(durMs);
            track.stop();
            track.release();
        } catch (Throwable ignored) {
        }
    }
}
