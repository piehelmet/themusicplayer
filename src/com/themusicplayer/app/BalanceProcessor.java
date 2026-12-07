package com.themusicplayer.app;

import androidx.media3.common.C;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.common.audio.BaseAudioProcessor;

import java.nio.ByteBuffer;

/**
 * Applies a stereo balance to PCM audio flowing through Media3.
 *
 * <p>0 = full left, 0.5 = centre, 1 = full right. Mono and any channels beyond the
 * first two pass through untouched, so files do not fail to play when balance is set.
 */
final class BalanceProcessor extends BaseAudioProcessor {
    private volatile float balance = 0.5f;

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

        float leftGain = Math.min(1f, 2f * (1f - balance));
        float rightGain = Math.min(1f, 2f * balance);

        ByteBuffer out = replaceOutputBuffer(frames * frameSize);
        if (channels == 1) {
            out.put(input);
        } else {
            for (int f = 0; f < frames; f++) {
                for (int ch = 0; ch < channels; ch++) {
                    float gain = ch == 0 ? leftGain : ch == 1 ? rightGain : 1f;
                    if (isFloat) {
                        out.putFloat(input.getFloat() * gain);
                    } else {
                        out.putShort((short) (input.getShort() * gain));
                    }
                }
            }
        }
        out.flip();
    }
}
