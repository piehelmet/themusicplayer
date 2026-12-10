package com.themusicplayer.app;

import androidx.media3.common.C;
import androidx.media3.common.audio.BaseAudioProcessor;

import java.nio.ByteBuffer;
import java.util.List;

/**
 * Equalizer built from biquads, followed by a preamp and an optional soft
 * limiter. Supports the fixed 10-band graphic layout and a parametric profile
 * (peaking and shelf filters, as exported by AutoEQ). Runs in the Media3 audio
 * sink, so it applies to both the active and crossfade-incoming players.
 */
final class EqProcessor extends BaseAudioProcessor {
    static final float[] FREQS = {31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f};
    private static final float Q = 1.1f;
    private static final int BANDS = FREQS.length;
    private static final int MAX_BANDS = ParametricEq.MAX_BANDS;

    private volatile boolean enabled;
    private volatile boolean parametric;
    private volatile float[] gainsDb = new float[BANDS];
    private volatile ParametricEq.Band[] paramBands = new ParametricEq.Band[0];
    private volatile float preampDb;
    private volatile boolean limiter;
    private volatile long version;

    private long appliedVersion = -1;
    private int sampleRate;
    private int channels;
    private Biquad[][] filters;

    void setSettings(boolean enabled, float[] gainsDb, float preampDb, boolean limiter) {
        float[] copy = new float[BANDS];
        if (gainsDb != null) System.arraycopy(gainsDb, 0, copy, 0, Math.min(gainsDb.length, BANDS));
        this.gainsDb = copy;
        this.enabled = enabled;
        this.preampDb = Math.max(-24f, Math.min(24f, preampDb));
        this.limiter = limiter;
        version++;
    }

    void setParametric(boolean on, List<ParametricEq.Band> bands) {
        ParametricEq.Band[] copy = new ParametricEq.Band[0];
        if (bands != null) copy = bands.toArray(new ParametricEq.Band[0]);
        if (copy.length > MAX_BANDS) {
            ParametricEq.Band[] clipped = new ParametricEq.Band[MAX_BANDS];
            System.arraycopy(copy, 0, clipped, 0, MAX_BANDS);
            copy = clipped;
        }
        this.parametric = on;
        this.paramBands = copy;
        version++;
    }

    @Override
    protected AudioFormat onConfigure(AudioFormat inputFormat) throws UnhandledAudioFormatException {
        if (inputFormat.encoding != C.ENCODING_PCM_16BIT
                && inputFormat.encoding != C.ENCODING_PCM_FLOAT) {
            throw new UnhandledAudioFormatException(inputFormat);
        }
        sampleRate = inputFormat.sampleRate;
        channels = inputFormat.channelCount;
        filters = new Biquad[MAX_BANDS][channels];
        for (int b = 0; b < MAX_BANDS; b++) {
            for (int c = 0; c < channels; c++) filters[b][c] = new Biquad();
        }
        appliedVersion = -1;
        return inputFormat;
    }

    @Override
    public void queueInput(ByteBuffer input) {
        int ch = inputAudioFormat.channelCount;
        boolean isFloat = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT;
        int bytesPerSample = isFloat ? 4 : 2;
        int frameSize = bytesPerSample * ch;
        int frames = input.remaining() / frameSize;
        if (frames <= 0) {
            input.position(input.limit());
            return;
        }

        if (!enabled || filters == null) {
            ByteBuffer out = replaceOutputBuffer(input.remaining());
            out.put(input);
            out.flip();
            return;
        }

        if (appliedVersion != version) {
            rebuild();
            appliedVersion = version;
        }

        int count = parametric ? paramBands.length : BANDS;
        float preamp = (float) Math.pow(10, preampDb / 20.0);
        ByteBuffer out = replaceOutputBuffer(frames * frameSize);
        for (int f = 0; f < frames; f++) {
            for (int c = 0; c < ch; c++) {
                float x = isFloat ? input.getFloat() : input.getShort() / 32768f;
                for (int b = 0; b < count; b++) x = filters[b][c].process(x);
                x *= preamp;
                if (limiter) x = softClip(x);
                if (isFloat) {
                    out.putFloat(x);
                } else {
                    out.putShort((short) Math.max(-32768, Math.min(32767,
                            Math.round(x * 32768f))));
                }
            }
        }
        out.flip();
    }

    private void rebuild() {
        if (parametric) {
            for (int b = 0; b < paramBands.length; b++) {
                ParametricEq.Band band = paramBands[b];
                for (int c = 0; c < channels; c++) {
                    Biquad filter = filters[b][c];
                    if (ParametricEq.LOW_SHELF.equals(band.type)) {
                        filter.setLowShelf(sampleRate, band.freq, band.q, band.gainDb);
                    } else if (ParametricEq.HIGH_SHELF.equals(band.type)) {
                        filter.setHighShelf(sampleRate, band.freq, band.q, band.gainDb);
                    } else {
                        filter.setPeaking(sampleRate, band.freq, band.q, band.gainDb);
                    }
                }
            }
        } else {
            for (int b = 0; b < BANDS; b++) {
                float db = gainsDb == null ? 0f : gainsDb[b];
                for (int c = 0; c < channels; c++) {
                    filters[b][c].setPeaking(sampleRate, FREQS[b], Q, db);
                }
            }
        }
    }

    /** Keeps peaks just below full scale instead of hard clipping boosted bands. */
    private static float softClip(float x) {
        final float t = 0.95f;
        float a = Math.abs(x);
        if (a <= t) return x;
        float y = t + (1f - t) * (float) Math.tanh((a - t) / (1f - t));
        return x < 0 ? -y : y;
    }

    @Override
    protected void onFlush() {
        if (filters == null) return;
        for (Biquad[] band : filters) {
            if (band != null) for (Biquad filter : band) if (filter != null) filter.reset();
        }
    }

    @Override
    protected void onReset() {
        filters = null;
        appliedVersion = -1;
    }

    /** Direct Form I biquad with per-channel state. */
    private static final class Biquad {
        private float b0 = 1f, b1, b2, a1, a2;
        private float x1, x2, y1, y2;

        void setPeaking(float fs, float freq, float q, float db) {
            if (Math.abs(db) < 0.01f || fs <= 0 || freq <= 0) {
                identity();
                return;
            }
            double w0 = w0(fs, freq);
            double cos = Math.cos(w0);
            double alpha = Math.sin(w0) / (2.0 * q);
            double a = Math.pow(10.0, db / 40.0);
            double a0 = 1.0 + alpha / a;
            b0 = (float) ((1.0 + alpha * a) / a0);
            b1 = (float) (-2.0 * cos / a0);
            b2 = (float) ((1.0 - alpha * a) / a0);
            a1 = (float) (-2.0 * cos / a0);
            a2 = (float) ((1.0 - alpha / a) / a0);
        }

        void setLowShelf(float fs, float freq, float q, float db) {
            if (Math.abs(db) < 0.01f || fs <= 0 || freq <= 0) {
                identity();
                return;
            }
            double w0 = w0(fs, freq);
            double cos = Math.cos(w0);
            double alpha = Math.sin(w0) / (2.0 * q);
            double a = Math.pow(10.0, db / 40.0);
            double sqrtA = Math.sqrt(a);
            double a0 = (a + 1) + (a - 1) * cos + 2 * sqrtA * alpha;
            b0 = (float) (a * ((a + 1) - (a - 1) * cos + 2 * sqrtA * alpha) / a0);
            b1 = (float) (2 * a * ((a - 1) - (a + 1) * cos) / a0);
            b2 = (float) (a * ((a + 1) - (a - 1) * cos - 2 * sqrtA * alpha) / a0);
            a1 = (float) (-2 * ((a - 1) + (a + 1) * cos) / a0);
            a2 = (float) (((a + 1) + (a - 1) * cos - 2 * sqrtA * alpha) / a0);
        }

        void setHighShelf(float fs, float freq, float q, float db) {
            if (Math.abs(db) < 0.01f || fs <= 0 || freq <= 0) {
                identity();
                return;
            }
            double w0 = w0(fs, freq);
            double cos = Math.cos(w0);
            double alpha = Math.sin(w0) / (2.0 * q);
            double a = Math.pow(10.0, db / 40.0);
            double sqrtA = Math.sqrt(a);
            double a0 = (a + 1) - (a - 1) * cos + 2 * sqrtA * alpha;
            b0 = (float) (a * ((a + 1) + (a - 1) * cos + 2 * sqrtA * alpha) / a0);
            b1 = (float) (-2 * a * ((a - 1) + (a + 1) * cos) / a0);
            b2 = (float) (a * ((a + 1) + (a - 1) * cos - 2 * sqrtA * alpha) / a0);
            a1 = (float) (2 * ((a - 1) - (a + 1) * cos) / a0);
            a2 = (float) (((a + 1) - (a - 1) * cos - 2 * sqrtA * alpha) / a0);
        }

        private static double w0(float fs, float freq) {
            double w = 2.0 * Math.PI * freq / fs;
            return Math.min(w, Math.PI);
        }

        private void identity() {
            b0 = 1f;
            b1 = b2 = a1 = a2 = 0f;
        }

        float process(float x) {
            float y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
            x2 = x1;
            x1 = x;
            y2 = y1;
            y1 = y;
            return y;
        }

        void reset() {
            x1 = x2 = y1 = y2 = 0f;
        }
    }
}
