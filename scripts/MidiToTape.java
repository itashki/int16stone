import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import javax.sound.midi.MetaMessage;
import javax.sound.midi.MidiEvent;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.Sequence;
import javax.sound.midi.ShortMessage;
import javax.sound.midi.Track;

/**
 * Turns a MIDI file into a Punch Tape file for the instrument blocks (format: the {@code Instrument} class, or any
 * instrument's tooltip). Each tape channel drives one instrument block; the header comments say which instrument to
 * wire to which channel (wire colour). Put the output in {@code <game dir>/punch_cards/} and import it with the Punch
 * Card Archive.
 *
 * <pre>
 *   nix develop -c java scripts/MidiToTape.java song.mid                 # what is in the file: tracks, programs, notes
 *   nix develop -c java scripts/MidiToTape.java song.mid out.txt [options]
 * </pre>
 * Options:
 * <ul>
 *   <li>{@code --ch N=instrument} play MIDI channel N (1-16) on that instrument (an id such as piano or synth_lead), or
 *       {@code --ch N=off} to leave it out. Without one, General MIDI programs and the drum channel (10) decide.</li>
 *   <li>{@code --transpose N=semitones} shift MIDI channel N.</li>
 *   <li>{@code --offset seconds} move everything later (or earlier, negative); {@code --trim} starts at the first note.</li>
 *   <li>{@code --max-steps N} the tape's size (default 4096, the server's default limit); notes past it are cut.</li>
 *   <li>{@code --name text} the tape's name.</li>
 * </ul>
 * A step lasts one redstone tick (0.1 s, the Punch Card Reader at period 1); a note that falls between steps gets the
 * late bit, so notes land on a 0.05 s grid. Notes louder relative to the loudest one get a higher volume.
 */
public class MidiToTape {
    static final String[] INSTRUMENTS = {"kick_drum", "snare_drum", "hi_hat", "crash_cymbal", "synth_bass", "bass_guitar", "piano",
        "organ", "bells", "strings", "harp", "flute", "brass", "synth_lead", "electric_guitar", "choir"};
    static final int KICK = 0, SNARE = 1, HAT = 2, CRASH = 3, SYNTH_BASS = 4, BASS = 5, PIANO = 6, ORGAN = 7, BELLS = 8,
        STRINGS = 9, HARP = 10, FLUTE = 11, BRASS = 12, LEAD = 13, GUITAR = 14, CHOIR = 15;
    static final String[] COLORS = {"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "light_gray",
        "cyan", "purple", "blue", "brown", "green", "red", "black"};
    static final double HALF = 0.05; // seconds per half step: the late bit's resolution
    static final int CHANNELS = 16;

    /** A note as it will be played: times in half steps. */
    record Note(int start, int end, int instrument, int pitch, int variant, double loud, int midiChannel) {}

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            System.err.println("usage: java scripts/MidiToTape.java song.mid [out.txt] [--ch N=instrument|off] [--transpose N=semitones] "
                    + "[--offset seconds] [--trim] [--max-steps N] [--name text]");
            System.exit(2);
        }
        File in = new File(args[0]);
        String out = args.length > 1 && !args[1].startsWith("--") ? args[1] : null;
        Map<Integer, Integer> chMap = new HashMap<>(), transpose = new HashMap<>();
        double offset = 0;
        boolean trim = false;
        int maxSteps = 4096;
        String name = in.getName().replaceFirst("\\.midi?$", "");
        for (int i = out == null ? 1 : 2; i < args.length; i++) {
            switch (args[i]) {
                case "--ch" -> {
                    String[] kv = args[++i].split("=");
                    int idx = kv[1].equals("off") ? -1 : Arrays.asList(INSTRUMENTS).indexOf(kv[1]);
                    if (idx < 0 && !kv[1].equals("off")) throw new IllegalArgumentException("no instrument " + kv[1]);
                    chMap.put(Integer.parseInt(kv[0]) - 1, idx);
                }
                case "--transpose" -> {
                    String[] kv = args[++i].split("=");
                    transpose.put(Integer.parseInt(kv[0]) - 1, Integer.parseInt(kv[1]));
                }
                case "--offset" -> offset = Double.parseDouble(args[++i]);
                case "--trim" -> trim = true;
                case "--max-steps" -> maxSteps = Integer.parseInt(args[++i]);
                case "--name" -> name = args[++i];
                default -> throw new IllegalArgumentException("unknown option " + args[i]);
            }
        }

        Sequence seq = MidiSystem.getSequence(in);
        Timing timing = new Timing(seq);
        List<Raw> raw = read(seq, timing);
        if (out == null) {
            info(seq, timing, raw);
            return;
        }

        // map to instruments
        List<Note> notes = new ArrayList<>();
        double first = raw.stream().mapToDouble(r -> r.start).min().orElse(0);
        double shift = offset - (trim ? first : 0);
        double maxLoud = 0;
        for (Raw r : raw) {
            int[] m = chMap.containsKey(r.channel) ? (chMap.get(r.channel) < 0 ? null : mapped(chMap.get(r.channel), r.key))
                    : r.channel == 9 ? drum(r.key) : melodic(r.program, r.key);
            if (m == null) continue;
            int pitch = Math.max(1, Math.min(127, m[1] + transpose.getOrDefault(r.channel, 0)));
            int start = (int) Math.round((r.start + shift) / HALF);
            if (start < 0) continue;
            int end = Math.max(start + 1, (int) Math.round((r.end + shift) / HALF));
            boolean drum = m[0] <= CRASH;
            notes.add(new Note(start, drum ? start + 1 : end, m[0], pitch, m[2], r.loud, r.channel));
            maxLoud = Math.max(maxLoud, r.loud);
        }

        // give the instruments channels: one each that plays, then more where they save the most notes
        int[] demand = new int[INSTRUMENTS.length];
        Map<Integer, List<Note>> byInst = new TreeMap<>();
        for (Note n : notes) byInst.computeIfAbsent(n.instrument, k -> new ArrayList<>()).add(n);
        if (byInst.size() > CHANNELS) throw new IllegalStateException("more instruments than channels");
        for (int i : byInst.keySet()) demand[i] = 1;
        int used = byInst.size();
        while (used < CHANNELS) {
            int best = -1, bestGain = 0;
            for (var e : byInst.entrySet()) {
                int i = e.getKey();
                int gain = allocate(e.getValue(), demand[i]).cost() - allocate(e.getValue(), demand[i] + 1).cost();
                if (gain > bestGain) {
                    bestGain = gain;
                    best = i;
                }
            }
            if (best < 0) break;
            demand[best]++;
            used++;
        }

        // lay the notes on the tape
        int lastHalf = notes.stream().mapToInt(Note::end).max().orElse(0);
        int steps = Math.min(maxSteps, lastHalf / 2 + 2);
        short[] tape = new short[steps * CHANNELS];
        List<String> header = new ArrayList<>();
        int channel = 0, dropped = 0, cut = 0, kept = 0;
        for (var e : byInst.entrySet()) {
            int inst = e.getKey();
            Allocation a = allocate(e.getValue(), demand[inst]);
            dropped += a.dropped;
            cut += a.cut;
            for (int c = 0; c < demand[inst]; c++, channel++) {
                header.add("# channel " + channel + " (" + COLORS[channel] + " wire): " + INSTRUMENTS[inst]);
                for (Note n : a.voices.get(c)) {
                    kept += write(tape, steps, channel, n, (int) Math.max(0, Math.min(15, Math.round(n.loud / maxLoud * 16) - 1)));
                }
            }
        }
        if (lastHalf / 2 + 2 > maxSteps) System.err.printf("the song needs %d steps; cut at %d%n", lastHalf / 2 + 2, maxSteps);

        StringBuilder b = new StringBuilder();
        b.append("# name: ").append(name).append('\n');
        b.append("# made by scripts/MidiToTape.java from ").append(in.getName()).append("; Punch Card Reader period 1\n");
        header.forEach(h -> b.append(h).append('\n'));
        for (int s = 0; s < steps; s++) {
            for (int c = 0; c < CHANNELS; c++) b.append(tape[s * CHANNELS + c]).append(c == CHANNELS - 1 ? '\n' : ' ');
        }
        Files.writeString(new File(out).toPath(), b);
        header.forEach(System.out::println);
        System.out.printf("%d steps (%.1f s), %d notes; for lack of channels %d left out, %d cut short%n", steps, steps * 0.1, kept, dropped, cut);
    }

    /** Writes a note on one channel: its value from its first step, held to its end, silence after unless the next note starts there. */
    static int write(short[] tape, int steps, int ch, Note n, int volume) {
        int step = n.start / 2, end = Math.max(step + 1, (n.end + 1) / 2);
        if (step >= steps) return 0;
        int v = (n.pitch & 0x7f) | volume << 7 | (n.start % 2 == 1 ? 1 << 11 : 0) | (n.variant & 7) << 13;
        // the block plays on a change: the same note again flips the retrigger bit
        int before = step > 0 ? tape[(step - 1) * CHANNELS + ch] & 0xffff : 0;
        if (before != 0 && (before & ~(1 << 12)) == v) v |= ~before & 1 << 12;
        for (int s = step; s < Math.min(end, steps); s++) tape[s * CHANNELS + ch] = (short) v;
        // a later note on this channel overwrites from its own first step on
        if (end < steps) tape[end * CHANNELS + ch] = 0;
        return 1;
    }

    record Allocation(List<List<Note>> voices, int dropped, int cut) {
        /** How bad it is: a note left out weighs four that end early. */
        int cost() {
            return 4 * dropped + cut;
        }
    }

    /**
     * Spreads one instrument's notes over {@code channels} channels. A note takes a free channel; with none free it
     * takes the one whose note began first, which is then cut short. Notes that start in the same step on the same
     * instrument with no channel left are left out.
     */
    static Allocation allocate(List<Note> notes, int channels) {
        List<Note> sorted = new ArrayList<>(notes);
        sorted.sort(Comparator.comparingInt((Note n) -> n.start / 2).thenComparing(n -> -n.loud).thenComparing(n -> -n.pitch));
        List<List<Note>> voices = new ArrayList<>();
        for (int i = 0; i < channels; i++) voices.add(new ArrayList<>());
        int dropped = 0, cut = 0;
        for (Note n : sorted) {
            int step = n.start / 2, pick = -1;
            long oldest = Long.MAX_VALUE;
            for (int c = 0; c < channels; c++) {
                List<Note> v = voices.get(c);
                if (v.isEmpty()) {
                    pick = c;
                    break;
                }
                Note last = v.get(v.size() - 1);
                int lastStep = last.start / 2, lastEnd = Math.max(lastStep + 1, (last.end + 1) / 2);
                if (lastEnd <= step) {
                    pick = c;
                    break;
                }
                if (lastStep < step && lastStep < oldest) {
                    oldest = lastStep;
                    pick = c;
                }
            }
            if (pick < 0) {
                dropped++;
                continue;
            }
            List<Note> v = voices.get(pick);
            if (!v.isEmpty()) {
                Note last = v.get(v.size() - 1);
                if (Math.max(last.start / 2 + 1, (last.end + 1) / 2) > step) {
                    cut++;
                    v.set(v.size() - 1, new Note(last.start, 2 * step, last.instrument, last.pitch, last.variant, last.loud, last.midiChannel));
                }
            }
            v.add(n);
        }
        return new Allocation(voices, dropped, cut);
    }

    // ---- General MIDI -------------------------------------------------------------------------------------------------

    static int[] mapped(int instrument, int key) {
        return instrument <= CRASH ? drumAs(instrument, key) : new int[] {instrument, key, 0};
    }

    /** A key on a channel forced to a drum: the drum's own sound, tuned by nothing. */
    static int[] drumAs(int instrument, int key) {
        return new int[] {instrument, 60, 0};
    }

    /** The General MIDI drum map (channel 10): {instrument, pitch (60 = untuned), variant}, or null to leave out. */
    static int[] drum(int key) {
        return switch (key) {
            case 35, 36 -> new int[] {KICK, 60, 0};
            case 38, 40 -> new int[] {SNARE, 60, 0};
            case 39 -> new int[] {SNARE, 60, 1};
            case 37 -> new int[] {SNARE, 60, 2};
            case 42 -> new int[] {HAT, 60, 0};
            case 46 -> new int[] {HAT, 60, 1};
            case 44 -> new int[] {HAT, 60, 2};
            case 49, 52, 55, 57 -> new int[] {CRASH, 60, 0};
            case 51, 53, 59 -> new int[] {CRASH, 60, 1};
            // toms: a kick tuned up, higher toms higher
            case 41, 43, 45, 47, 48, 50 -> new int[] {KICK, 60 + (key - 41), 0};
            case 54, 56, 69, 70, 82 -> new int[] {HAT, 66, 0}; // tambourine, cowbell, cabasa, maracas, shaker
            default -> null;
        };
    }

    /** A General MIDI program on a melodic channel: {instrument, pitch, variant}, or null to leave out. */
    static int[] melodic(int program, int key) {
        int i;
        if (program <= 5 || program == 7) i = PIANO;
        else if (program == 6) i = HARP; // harpsichord
        else if (program <= 15) i = BELLS;
        else if (program <= 20) i = ORGAN;
        else if (program <= 23) i = FLUTE; // accordion, harmonica
        else if (program <= 28) i = HARP; // clean guitars: a pluck
        else if (program <= 31) i = GUITAR;
        else if (program <= 37) i = BASS;
        else if (program <= 39) i = SYNTH_BASS;
        else if (program <= 44) i = STRINGS;
        else if (program <= 46) i = HARP; // pizzicato, harp
        else if (program == 47) return new int[] {KICK, key, 0}; // timpani
        else if (program <= 51) i = STRINGS;
        else if (program <= 54) i = CHOIR;
        else if (program <= 67) i = BRASS; // brass and saxes
        else if (program <= 79) i = FLUTE; // reeds and pipes
        else if (program <= 87) i = LEAD;
        else if (program == 91) i = CHOIR;
        else if (program <= 103) i = STRINGS; // pads and effects
        else if (program <= 108) i = HARP; // sitar, banjo, shamisen, koto, kalimba
        else if (program <= 111) i = FLUTE;
        else if (program <= 114) i = BELLS;
        else if (program <= 118) return new int[] {KICK, key, 0};
        else if (program == 119) return new int[] {CRASH, 60, 0};
        else return null; // sound effects
        return new int[] {i, key, 0};
    }

    // ---- reading the file -----------------------------------------------------------------------------------------

    record Raw(double start, double end, int channel, int program, int key, double loud, int track) {}

    /** Ticks to seconds through every tempo change. */
    static final class Timing {
        final TreeMap<Long, double[]> map = new TreeMap<>(); // tick -> {seconds at that tick, seconds per tick after it}
        final Sequence seq;

        Timing(Sequence seq) {
            this.seq = seq;
            if (seq.getDivisionType() != Sequence.PPQ) {
                double spt = 1 / (seq.getDivisionType() * seq.getResolution());
                map.put(0L, new double[] {0, spt});
                return;
            }
            TreeMap<Long, Integer> tempos = new TreeMap<>();
            tempos.put(0L, 500000);
            for (Track t : seq.getTracks())
                for (int i = 0; i < t.size(); i++) {
                    MidiEvent e = t.get(i);
                    if (e.getMessage() instanceof MetaMessage m && m.getType() == 0x51) {
                        byte[] d = m.getData();
                        tempos.put(e.getTick(), (d[0] & 255) << 16 | (d[1] & 255) << 8 | d[2] & 255);
                    }
                }
            double secs = 0;
            long lastTick = 0;
            double spt = 0;
            for (var e : tempos.entrySet()) {
                secs += (e.getKey() - lastTick) * spt;
                spt = e.getValue() / 1e6 / seq.getResolution();
                map.put(e.getKey(), new double[] {secs, spt});
                lastTick = e.getKey();
            }
        }

        double seconds(long tick) {
            var e = map.floorEntry(tick);
            return e.getValue()[0] + (tick - e.getKey()) * e.getValue()[1];
        }
    }

    static List<Raw> read(Sequence seq, Timing timing) {
        List<Raw> notes = new ArrayList<>();
        Track[] tracks = seq.getTracks();
        // events of all tracks in time order, so a program change on one track reaches notes on another
        List<long[]> order = new ArrayList<>();
        for (int t = 0; t < tracks.length; t++) for (int i = 0; i < tracks[t].size(); i++) order.add(new long[] {tracks[t].get(i).getTick(), t, i});
        order.sort(Comparator.comparingLong((long[] a) -> a[0]).thenComparingLong(a -> a[1]).thenComparingLong(a -> a[2]));
        int[] program = new int[16], volume = new int[16], expression = new int[16];
        Arrays.fill(volume, 100);
        Arrays.fill(expression, 127);
        Map<Integer, List<double[]>> open = new HashMap<>(); // channel*128+key -> {start, velocity, program, loud, track}
        for (long[] o : order) {
            MidiEvent e = tracks[(int) o[1]].get((int) o[2]);
            if (!(e.getMessage() instanceof ShortMessage m)) continue;
            int ch = m.getChannel(), cmd = m.getCommand(), d1 = m.getData1(), d2 = m.getData2();
            double time = timing.seconds(e.getTick());
            if (cmd == ShortMessage.PROGRAM_CHANGE) program[ch] = d1;
            else if (cmd == ShortMessage.CONTROL_CHANGE && d1 == 7) volume[ch] = d2;
            else if (cmd == ShortMessage.CONTROL_CHANGE && d1 == 11) expression[ch] = d2;
            else if (cmd == ShortMessage.NOTE_ON && d2 > 0) {
                double loud = d2 / 127.0 * volume[ch] / 127.0 * expression[ch] / 127.0;
                open.computeIfAbsent(ch * 128 + d1, k -> new ArrayList<>()).add(new double[] {time, d2, program[ch], loud, o[1]});
            } else if (cmd == ShortMessage.NOTE_OFF || cmd == ShortMessage.NOTE_ON) {
                List<double[]> s = open.get(ch * 128 + d1);
                if (s == null || s.isEmpty()) continue;
                double[] n = s.remove(0);
                if (loudEnough(n[3])) notes.add(new Raw(n[0], time, ch, (int) n[2], d1, n[3], (int) n[4]));
            }
        }
        return notes;
    }

    static boolean loudEnough(double loud) {
        return loud > 0.01;
    }

    /** The most notes sounding at once on the tape's grid (a step), counting a note from its step to its end. */
    static int polyphony(List<Raw> notes) {
        TreeMap<Integer, Integer> d = new TreeMap<>();
        for (Raw r : notes) {
            int a = (int) Math.round(r.start / HALF) / 2, b = Math.max(a + 1, ((int) Math.round(r.end / HALF) + 1) / 2);
            d.merge(a, 1, Integer::sum);
            d.merge(b, -1, Integer::sum);
        }
        int now = 0, max = 0;
        for (int v : d.values()) max = Math.max(max, now += v);
        return max;
    }

    static void info(Sequence seq, Timing timing, List<Raw> notes) {
        System.out.printf("%.1f s, %d tracks, %s%n", timing.seconds(seq.getTickLength()), seq.getTracks().length,
                seq.getDivisionType() == Sequence.PPQ ? "tempo " + Math.round(60 / (timing.map.firstEntry().getValue()[1] * seq.getResolution())) + " bpm at the start" : "SMPTE");
        Map<String, int[]> parts = new LinkedHashMap<>(); // track/channel/program -> {notes, low, high}
        Map<Integer, String> trackNames = new HashMap<>();
        Track[] tracks = seq.getTracks();
        for (int t = 0; t < tracks.length; t++)
            for (int i = 0; i < tracks[t].size(); i++)
                if (tracks[t].get(i).getMessage() instanceof MetaMessage m && m.getType() == 3 && !trackNames.containsKey(t))
                    trackNames.put(t, new String(m.getData()).strip());
        double first = Double.MAX_VALUE;
        for (Raw r : notes) {
            first = Math.min(first, r.start);
            String key = String.format("track %2d %-20s ch %2d program %3d", r.track, "\"" + trackNames.getOrDefault(r.track, "") + "\"", r.channel + 1, r.program);
            int[] p = parts.computeIfAbsent(key, k -> new int[] {0, 127, 0});
            p[0]++;
            p[1] = Math.min(p[1], r.key);
            p[2] = Math.max(p[2], r.key);
        }
        System.out.printf("first note at %.2f s%n", first == Double.MAX_VALUE ? 0 : first);
        for (var e : parts.entrySet()) {
            String[] w = e.getKey().trim().split("\\s+");
            int ch = Integer.parseInt(w[w.length - 3]) - 1, program = Integer.parseInt(w[w.length - 1]);
            int[] m = ch == 9 ? new int[] {-2} : melodic(program, 60);
            String as = m == null ? "(left out)" : m[0] == -2 ? "drums" : INSTRUMENTS[m[0]];
            int poly = polyphony(notes.stream().filter(r -> r.channel == ch && r.program == program).toList());
            System.out.printf("%s  %5d notes  keys %3d-%3d  up to %d at once  -> %s%n", e.getKey(), e.getValue()[0], e.getValue()[1],
                    e.getValue()[2], poly, as);
        }
    }
}
