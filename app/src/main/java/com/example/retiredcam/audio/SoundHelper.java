package com.example.retiredcam.audio;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.util.Log;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * Procedural camera sounds synthesized at runtime as 16-bit mono 44.1 kHz PCM.
 * PCM buffers and static AudioTracks are prepared once on a dedicated audio thread; UI callers only
 * enqueue preallocated playback commands, so tick/shutter calls never synthesize or open tracks.
 */
public final class SoundHelper {
    private static final String TAG = "SoundHelper";
    private static final int SAMPLE_RATE = 44_100;
    private static final int TICK_VOICES = 3;
    private static final double TWO_PI = Math.PI * 2.0;

    private final ExecutorService audioExecutor;
    private final AudioTrack[] tickTracks = new AudioTrack[TICK_VOICES];
    private AudioTrack shutterTrack;
    private AudioTrack reloadTrack;
    private AudioTrack lensWhirTrack;
    private int nextTickVoice;
    private volatile boolean released;

    private final Runnable initializeCommand = this::initializeAudio;
    private final Runnable tickCommand = this::playTickOnAudioThread;
    private final Runnable shutterCommand = this::playShutterOnAudioThread;
    private final Runnable reloadCommand = this::playReloadOnAudioThread;
    private final Runnable lensWhirCommand = this::playLensWhirOnAudioThread;
    private final Runnable releaseCommand = this::releaseOnAudioThread;

    public SoundHelper() {
        audioExecutor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "RetiredCam-Audio");
            thread.setDaemon(true);
            return thread;
        });
        audioExecutor.execute(initializeCommand);
    }

    public void playTick() {
        executeIfActive(tickCommand);
    }

    public void playShutter() {
        executeIfActive(shutterCommand);
    }

    public void playReload() {
        executeIfActive(reloadCommand);
    }

    public void playLensWhir() {
        executeIfActive(lensWhirCommand);
    }

    public void release() {
        if (released) {
            return;
        }
        released = true;
        try {
            audioExecutor.execute(releaseCommand);
        } catch (RejectedExecutionException ignored) {
            // Executor already stopped; nothing left to release.
        } finally {
            audioExecutor.shutdown();
        }
    }

    private void executeIfActive(Runnable command) {
        if (released) {
            return;
        }
        try {
            audioExecutor.execute(command);
        } catch (RejectedExecutionException ignored) {
            // Shutdown is already in progress.
        }
    }

    private void initializeAudio() {
        if (released) {
            return;
        }
        short[] tickPcm = buildTickPcm();
        short[] shutterPcm = buildShutterPcm();
        short[] reloadPcm = buildReloadPcm();
        short[] lensWhirPcm = buildLensWhirPcm();

        for (int i = 0; i < TICK_VOICES; i++) {
            tickTracks[i] = createStaticTrack(tickPcm, "tick-" + i);
        }
        shutterTrack = createStaticTrack(shutterPcm, "shutter");
        reloadTrack = createStaticTrack(reloadPcm, "reload");
        lensWhirTrack = createStaticTrack(lensWhirPcm, "lens-whir");
    }

    private void playTickOnAudioThread() {
        if (released) {
            return;
        }
        int voice = nextTickVoice;
        nextTickVoice = (nextTickVoice + 1) % TICK_VOICES;
        replay(tickTracks[voice], "tick");
    }

    private void playShutterOnAudioThread() {
        if (!released) {
            replay(shutterTrack, "shutter");
        }
    }

    private void playReloadOnAudioThread() {
        if (!released) {
            replay(reloadTrack, "reload");
        }
    }

    private void playLensWhirOnAudioThread() {
        if (!released) {
            replay(lensWhirTrack, "lens-whir");
        }
    }

    private void releaseOnAudioThread() {
        for (AudioTrack track : tickTracks) {
            releaseTrack(track);
        }
        releaseTrack(shutterTrack);
        releaseTrack(reloadTrack);
        releaseTrack(lensWhirTrack);
        shutterTrack = null;
        reloadTrack = null;
        lensWhirTrack = null;
    }

    private static AudioTrack createStaticTrack(short[] pcm, String name) {
        AudioTrack track = null;
        try {
            AudioAttributes attributes = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            AudioFormat format = new AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build();
            track = new AudioTrack.Builder()
                    .setAudioAttributes(attributes)
                    .setAudioFormat(format)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(pcm.length * Short.BYTES)
                    .build();
            if (track.getState() != AudioTrack.STATE_INITIALIZED) {
                Log.w(TAG, "AudioTrack not initialized for " + name);
                releaseTrack(track);
                return null;
            }
            int written = track.write(pcm, 0, pcm.length);
            if (written != pcm.length) {
                Log.w(TAG, "Short AudioTrack write for " + name + ": " + written);
                releaseTrack(track);
                return null;
            }
            return track;
        } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException error) {
            Log.w(TAG, "Unable to create sound: " + name, error);
            releaseTrack(track);
            return null;
        }
    }

    private static void replay(AudioTrack track, String name) {
        if (track == null) {
            return;
        }
        try {
            if (track.getState() != AudioTrack.STATE_INITIALIZED) {
                return;
            }
            if (track.getPlayState() != AudioTrack.PLAYSTATE_STOPPED) {
                track.stop();
            }
            track.reloadStaticData();
            track.play();
        } catch (IllegalStateException | UnsupportedOperationException error) {
            Log.w(TAG, "Unable to play sound: " + name, error);
        }
    }

    private static void releaseTrack(AudioTrack track) {
        if (track == null) {
            return;
        }
        try {
            if (track.getPlayState() != AudioTrack.PLAYSTATE_STOPPED) {
                track.stop();
            }
        } catch (IllegalStateException error) {
            Log.w(TAG, "Unable to stop AudioTrack during release", error);
        }
        try {
            track.release();
        } catch (RuntimeException error) {
            Log.w(TAG, "Unable to release AudioTrack", error);
        }
    }

    private static short[] buildTickPcm() {
        int count = samplesFor(0.038);
        float[] buffer = new float[count];
        Noise noise = new Noise(0x51A7L);
        for (int i = 0; i < count; i++) {
            double t = i / (double) SAMPLE_RATE;
            double body = Math.sin(TWO_PI * 2450.0 * t) * 0.62
                    + Math.sin(TWO_PI * 3910.0 * t) * 0.30;
            double envelope = Math.exp(-t * 118.0);
            double transientNoise = noise.next() * 0.35 * Math.exp(-t * 620.0);
            buffer[i] = (float) ((body * envelope + transientNoise) * 0.62);
        }
        applyEdgeFades(buffer, 1f, 3f);
        return toPcm16(buffer, 0.78f);
    }

    private static short[] buildShutterPcm() {
        double duration = 0.18;
        int count = samplesFor(duration);
        float[] buffer = new float[count];
        Noise noise = new Noise(0xA11CE5L);
        for (int i = 0; i < count; i++) {
            double t = i / (double) SAMPLE_RATE;
            // First mirror-up click.
            double firstEnv = Math.exp(-t * 170.0);
            double first = Math.sin(TWO_PI * 1850.0 * t) * 0.55 * firstEnv
                    + noise.next() * 0.55 * Math.exp(-t * 260.0);
            // Second curtain thunk a few milliseconds later.
            double second = 0.0;
            double t2 = t - 0.043;
            if (t2 >= 0.0) {
                double secondEnv = Math.exp(-t2 * 62.0);
                second = Math.sin(TWO_PI * 185.0 * t2) * 0.82 * secondEnv
                        + Math.sin(TWO_PI * 720.0 * t2) * 0.22 * secondEnv
                        + noise.next() * 0.32 * Math.exp(-t2 * 150.0);
            }
            buffer[i] = (float) (first * 0.55 + second * 0.62);
        }
        applyEdgeFades(buffer, 1f, 8f);
        return toPcm16(buffer, 0.82f);
    }

    private static short[] buildReloadPcm() {
        double duration = 0.44;
        int count = samplesFor(duration);
        float[] buffer = new float[count];
        Noise noise = new Noise(0xC1C1E5L);
        double[] ratchetStarts = {0.0, 0.048, 0.096, 0.144, 0.192, 0.240, 0.288, 0.336};
        for (int i = 0; i < count; i++) {
            double t = i / (double) SAMPLE_RATE;
            double value = 0.0;
            for (double start : ratchetStarts) {
                double dt = t - start;
                if (dt < 0.0 || dt > 0.075) {
                    continue;
                }
                double env = Math.exp(-dt * 190.0);
                double click = Math.sin(TWO_PI * 2250.0 * dt) * 0.45
                        + Math.sin(TWO_PI * 3620.0 * dt) * 0.24
                        + noise.next() * 0.36 * Math.exp(-dt * 420.0);
                value += click * env * 0.58;
            }
            // Low spring whirr underneath the ratchet, fading in and out.
            double whirrEnv = Math.sin(Math.PI * Math.min(1.0, t / duration));
            double frequency = 245.0 + 120.0 * (t / duration);
            value += Math.sin(TWO_PI * frequency * t) * 0.13 * whirrEnv * whirrEnv;
            buffer[i] = (float) value;
        }
        applyEdgeFades(buffer, 2f, 12f);
        return toPcm16(buffer, 0.80f);
    }

    private static short[] buildLensWhirPcm() {
        double duration = 0.19;
        int count = samplesFor(duration);
        float[] buffer = new float[count];
        Noise noise = new Noise(0x1E75A11L);
        double smoothedNoise = 0.0;
        for (int i = 0; i < count; i++) {
            double t = i / (double) SAMPLE_RATE;
            double progress = t / duration;
            double envelope = Math.sin(Math.PI * Math.min(1.0, progress));
            double frequency = 460.0 + 330.0 * progress;
            // Soft focus-motor glide with a touch of brushed mechanical noise.
            double tone = Math.sin(TWO_PI * frequency * t) * 0.62
                    + Math.sin(TWO_PI * frequency * 2.02 * t) * 0.16;
            smoothedNoise = smoothedNoise * 0.82 + noise.next() * 0.18;
            double motorNoise = smoothedNoise * 0.42;
            buffer[i] = (float) ((tone + motorNoise) * envelope * envelope * 0.36);
        }
        applyEdgeFades(buffer, 3f, 10f);
        return toPcm16(buffer, 0.42f);
    }

    private static int samplesFor(double seconds) {
        return Math.max(1, (int) Math.round(seconds * SAMPLE_RATE));
    }

    private static void applyEdgeFades(float[] samples, float fadeInMs, float fadeOutMs) {
        int fadeIn = Math.min(samples.length, Math.max(1, (int) Math.round(fadeInMs * SAMPLE_RATE / 1000.0)));
        int fadeOut = Math.min(samples.length, Math.max(1, (int) Math.round(fadeOutMs * SAMPLE_RATE / 1000.0)));
        for (int i = 0; i < fadeIn; i++) {
            samples[i] *= i / (float) fadeIn;
        }
        for (int i = 0; i < fadeOut; i++) {
            int index = samples.length - 1 - i;
            samples[index] *= i / (float) fadeOut;
        }
    }

    private static short[] toPcm16(float[] samples, float targetPeak) {
        float peak = 0f;
        for (float sample : samples) {
            peak = Math.max(peak, Math.abs(sample));
        }
        float gain = peak > 0f ? targetPeak / peak : 0f;
        short[] pcm = new short[samples.length];
        for (int i = 0; i < samples.length; i++) {
            float value = Math.max(-1f, Math.min(1f, samples[i] * gain));
            pcm[i] = (short) Math.round(value * Short.MAX_VALUE);
        }
        return pcm;
    }

    private static final class Noise {
        private long state;

        Noise(long seed) {
            this.state = seed != 0L ? seed : 0x9E3779B97F4A7C15L;
        }

        float next() {
            state ^= state << 13;
            state ^= state >>> 7;
            state ^= state << 17;
            return ((state >>> 40) / (float) (1 << 24)) * 2f - 1f;
        }
    }
}
