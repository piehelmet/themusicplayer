package com.themusicplayer.app;

import androidx.media3.common.C;
import androidx.media3.common.audio.BaseAudioProcessor;

import java.nio.ByteBuffer;

/**
 * Channel tools after the EQ: stereo balance, headphone crossfeed, mono downmix
 * and channel swap. Mono and channels beyond the first two are handled safely.
 */
final class BalanceProcessor extends BaseAudioProcessor {
    private volatile float balance = 0.5f;   // 0 = left, 0.5 = centre, 1 = right
    private volatile float crossfeed = 0f;   // 0..0.3 blend into the opposite ear
    private volatile boolean mono;
    private volatile boolean swap;

    void setChannel(float balance, float crossfeed, boolean mono, boolean swap) {
        this.balance = Math.max(0f, Math.min(1f, balance));
        this.crossfeed = Math.max(0f, Math.min(0.3f, crossfeed));
        this.mono = mono;
        this.swap = swap;
    }

    void setBalance(float value) {
        balance = Math.max(0f, Math.min(1f, value));
    }

    @Override
    protected AudioFormat onConfigure(AudioFormat inputFormat)
            throws UnhandledAudioFormatException {
        if (inputFormat.encoding != C.ENCODING_PCM_16BIT
                && inputFormat.encoding != C.ENCODING_PCM_FLOAT) {
            throw new UnhandledAudioFormatException(inputFormat);
        }
        return inputFormat;
    }

    @Override
    public void queueInput(ByteBuffer input) {
        int channels = inputAudioFormat.channelCount;
        boolean isFloat = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT;
        int bytesPerSample = isFloat ? 4 : 2;
        int frameSize = bytesPerSample * channels;
        int frames = input.remaining() / frameSize;
        if (frames <= 0) {
            input.position(input.limit());
            return;
        }

        ByteBuffer out = replaceOutputBuffer(frames * frameSize);
        if (channels == 1) {
            out.put(input);
            out.flip();
            return;
        }

        float leftGain = Math.min(1f, 2f * (1f - balance));
        float rightGain = Math.min(1f, 2f * balance);
        float x = crossfeed;
        float[] frame = channels > 2 ? new float[channels] : null;

        for (int f = 0; f < frames; f++) {
            float l0;
            float r0;
            if (isFloat) {
                l0 = input.getFloat();
                r0 = input.getFloat();
            } else {
                l0 = input.getShort() / 32768f;
                r0 = input.getShort() / 32768f;
            }
            if (channels > 2) {
                for (int c = 2; c < channels; c++) {
                    frame[c] = isFloat ? input.getFloat() : input.getShort() / 32768f;
                }
            }

            if (swap) {
                float t = l0;
                l0 = r0;
                r0 = t;
            }
            if (mono) {
                l0 = r0 = (l0 + r0) * 0.5f;
            } else if (x > 0f) {
                float l = l0, r = r0;
                l0 = l * (1f - x) + r * x;
                r0 = r * (1f - x) + l * x;
            }
            l0 *= leftGain;
            r0 *= rightGain;

            if (isFloat) {
                out.putFloat(l0);
                out.putFloat(r0);
                if (frame != null) for (int c = 2; c < channels; c++) out.putFloat(frame[c]);
            } else {
                out.putShort((short) Math.max(-32768, Math.min(32767, Math.round(l0 * 32768f))));
                out.putShort((short) Math.max(-32768, Math.min(32767, Math.round(r0 * 32768f))));
                if (frame != null) {
                    for (int c = 2; c < channels; c++) {
                        out.putShort((short) Math.max(-32768, Math.min(32767, Math.round(frame[c] * 32768f))));
                    }
                }
            }
        }
        out.flip();
    }
}
