package com.int16stone.client;

import com.int16stone.Instrument;
import com.int16stone.InstrumentBlockEntity;
import com.int16stone.Synth;
import com.mojang.logging.LogUtils;
import dev.ryanhcode.sable.companion.SableCompanion;
import java.nio.ShortBuffer;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC10;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;

/**
 * Plays the instrument blocks: the notes go to a {@link Synth}, whose mix a thread of its own feeds to one OpenAL
 * source in short buffers. Minecraft's own sound engine cannot carry it: it streams in one-second buffers (notes would
 * come late) and has only eight streaming channels. The source is stereo and sits on the listener, so this class pans
 * and attenuates each block itself (linear over {@link #RANGE} blocks, like a vanilla sound). Volume is the Records
 * slider (the listener already carries Master); a paused game renders silence.
 *
 * <p>When the sound engine reloads (an option or the device changed), Minecraft makes a new OpenAL context; the thread
 * sees it and builds its source again in it.
 */
public final class MusicOutput {
    private static final Logger LOG = LogUtils.getLogger();
    /** How far a block is heard, in blocks. */
    public static final double RANGE = 48;
    private static final int FRAMES = 1024, BUFFERS = 4; // about 23 ms each, so notes start within about 0.1 s

    private static final Synth SYNTH = new Synth();
    private static final Map<Long, Synth.Source> SOURCES = new HashMap<>(); // game thread only
    private static volatile float volume = 1;
    private static volatile boolean paused;
    private static Thread thread;

    private MusicOutput() {}

    /** A note event from an instrument block (game thread). */
    public static void note(Level level, BlockPos pos, Instrument instrument, int signal) {
        start();
        Synth.Source s = SOURCES.computeIfAbsent(pos.asLong(), p -> new Synth.Source());
        aim(s, pos);
        Instrument.Note note = Instrument.decode(signal);
        if (note.silent()) SYNTH.noteOff(s);
        else SYNTH.noteOn(s, instrument, note);
    }

    /** How far the mouth at {@code pos} is open now, 0-1. */
    public static float openness(BlockPos pos) {
        Synth.Source s = SOURCES.get(pos.asLong());
        return s == null ? 0 : Instrument.openness(s.pitch, s.level);
    }

    /** Once per client tick: the gains follow the camera, and gone blocks fall silent. */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        volume = mc.options.getSoundSourceVolume(SoundSource.RECORDS);
        paused = mc.isPaused();
        for (Iterator<Map.Entry<Long, Synth.Source>> it = SOURCES.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Long, Synth.Source> e = it.next();
            BlockPos pos = BlockPos.of(e.getKey());
            Synth.Source s = e.getValue();
            if (mc.level == null || !(mc.level.getBlockEntity(pos) instanceof InstrumentBlockEntity)) {
                SYNTH.forget(s);
                it.remove();
            } else {
                aim(s, pos);
            }
        }
    }

    /** The source's gain toward each ear, from where the camera is and looks. */
    private static void aim(Synth.Source s, BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        Camera camera = mc.gameRenderer.getMainCamera();
        // a block on a Sable ship sits in a plot far away; where the ship is now is where it sounds
        Vec3 at = mc.level == null ? Vec3.atCenterOf(pos) : SableCompanion.INSTANCE.projectOutOfSubLevel(mc.level, Vec3.atCenterOf(pos));
        Vec3 to = at.subtract(camera.getPosition());
        double d = to.length();
        float att = (float) Math.max(0, 1 - d / RANGE);
        Vector3f left = camera.getLeftVector();
        // -1 right .. 1 left, kept off the extremes so a block beside you still reaches both ears
        double p = d < 1e-3 ? 0 : 0.7 * (to.x * left.x() + to.y * left.y() + to.z * left.z()) / d;
        s.left = (float) (att * Math.min(1, Math.sqrt(1 + p)));
        s.right = (float) (att * Math.min(1, Math.sqrt(1 - p)));
    }

    private static synchronized void start() {
        if (thread != null) return;
        thread = new Thread(MusicOutput::run, "int16stone music");
        thread.setDaemon(true);
        thread.setPriority(Thread.MAX_PRIORITY - 1);
        thread.start();
    }

    private static void run() {
        long context = 0;
        int source = 0;
        int[] buffers = new int[BUFFERS];
        short[] pcm = new short[FRAMES * 2];
        ShortBuffer native_ = MemoryUtil.memAllocShort(FRAMES * 2);
        while (true) {
            try {
                long now = ALC10.alcGetCurrentContext();
                if (now == 0) {
                    context = 0;
                    Thread.sleep(50);
                    continue;
                }
                // a reload can make the new context at the old one's address, so also check the source still exists
                if (now != context || !AL10.alIsSource(source)) {
                    // a new context (first use or a reload): the old source went with the old context
                    AL10.alGetError();
                    source = AL10.alGenSources();
                    AL10.alGenBuffers(buffers);
                    if (AL10.alGetError() != AL10.AL_NO_ERROR) {
                        LOG.warn("int16stone: no OpenAL source for the instruments, retrying");
                        Thread.sleep(1000);
                        continue;
                    }
                    AL10.alSourcei(source, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
                    AL10.alSource3f(source, AL10.AL_POSITION, 0, 0, 0);
                    AL10.alSourcef(source, AL10.AL_ROLLOFF_FACTOR, 0);
                    for (int b : buffers) {
                        fill(b, pcm, native_);
                        AL10.alSourceQueueBuffers(source, b);
                    }
                    AL10.alSourcePlay(source);
                    context = now;
                    LOG.info("int16stone: instruments play through OpenAL source {}", source);
                }
                for (int done = AL10.alGetSourcei(source, AL10.AL_BUFFERS_PROCESSED); done > 0; done--) {
                    int b = AL10.alSourceUnqueueBuffers(source);
                    fill(b, pcm, native_);
                    AL10.alSourceQueueBuffers(source, b);
                }
                // an underrun stops the source; start it again
                if (AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) != AL10.AL_PLAYING) AL10.alSourcePlay(source);
                Thread.sleep(4);
            } catch (InterruptedException e) {
                return;
            } catch (RuntimeException e) {
                LOG.error("int16stone: instrument audio failed", e);
                context = 0;
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException ie) {
                    return;
                }
            }
        }
    }

    private static void fill(int buffer, short[] pcm, ShortBuffer out) {
        if (paused) java.util.Arrays.fill(pcm, (short) 0);
        else SYNTH.render(pcm, FRAMES, volume);
        out.clear();
        out.put(pcm).flip();
        AL10.alBufferData(buffer, AL10.AL_FORMAT_STEREO16, out, Synth.RATE);
    }
}
