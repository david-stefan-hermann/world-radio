package worldradio;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import worldradio.signal.Antenna;
import worldradio.signal.VolumeCurve;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * {@code config/worldradio.json}. The range, hearing and speaker volume settings are read by the server (the blocks carry their range to
 * the clients), {@code maxStations} by the client. A file from 0.1/0.2 with a
 * {@code ranges} list (or the {@code portableHearing} of 2.1.0, or a {@code directionalShare}) still loads: Gson skips the unknown entry and the file
 * is written back without it. A file from
 * 0.3 (no {@code configVersion}) holds the old default {@code antennaStep} 8, which is raised to the new default; one up to
 * version 5 the old default {@code hearingBase} 4, raised to 10 the same way.
 */
public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    /** Default hearing range of a radio without speakers; up to config version 5 it was 4. */
    private static final int HEARING_BASE = 10;
    private static Values values = new Values();

    /** Gson fills the fields; missing ones keep these defaults. */
    public static final class Values {
        static final int VERSION = 6;
        /** Format of this file; missing in files from 0.1 to 0.3. */
        int configVersion = VERSION;
        /** Range in blocks of a radio or amplifier without antenna blocks. */
        int baseRange = Antenna.BASE_RANGE;
        /** Blocks of range each antenna block on top adds. */
        int antennaStep = Antenna.STEP;
        /** Antenna blocks past this many add no range. */
        int maxAntenna = Antenna.MAX_ANTENNA;
        /** How far a radio without speakers can be heard, in blocks. */
        int hearingBase = HEARING_BASE;
        /** Blocks of hearing range each speaker connected to a radio adds. */
        int speakerStep = 4;
        /** The most speakers can raise a radio's hearing range to. */
        int hearingMax = 64;
        /** Points of volume each speaker connected to a radio adds to the radio's 100. */
        int speakerVolume = 5;
        /** How many stations one client plays at the same time (vanilla has 8 streaming channels). */
        int maxStations = 6;

        public int baseRange() {
            return Math.max(1, baseRange);
        }

        public int antennaStep() {
            return Math.max(0, antennaStep);
        }

        public int maxAntenna() {
            return Math.max(0, maxAntenna);
        }

        public int hearingBase() {
            return Math.max(1, hearingBase);
        }

        public int speakerStep() {
            return Math.max(0, speakerStep);
        }

        public int speakerVolume() {
            return Math.max(0, speakerVolume);
        }

        public int hearingMax() {
            return Math.max(hearingBase(), hearingMax);
        }

        public int maxStations() {
            return Math.clamp(maxStations, 1, 8);
        }
    }

    private Config() {
    }

    public static Values get() {
        return values;
    }

    /** Range in blocks with {@code antenna} antenna blocks on top. */
    public static int range(int antenna) {
        return Antenna.range(antenna, values.baseRange(), values.antennaStep(), values.maxAntenna());
    }

    /** A radio's hearing range in blocks with {@code speakers} speakers connected to it. */
    public static int hearing(int speakers) {
        return (int) Math.min(values.hearingMax(), values.hearingBase() + (long) Math.max(speakers, 0) * values.speakerStep());
    }

    /** How much louder than its own volume a radio with {@code speakers} speakers connected to it plays (1 = as set). */
    public static double loudness(int speakers) {
        return VolumeCurve.loudness(speakers, values.speakerVolume());
    }

    /** Speakers past this many add nothing to a radio. */
    public static int maxSpeakers() {
        int step = values.speakerStep();
        return step == 0 ? 0 : (values.hearingMax() - values.hearingBase() + step - 1) / step;
    }

    public static void load() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("worldradio.json");
        try {
            if (Files.exists(file)) {
                JsonObject json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                Values read = GSON.fromJson(json, Values.class);
                if (read != null) {
                    // 0.3 wrote its default step of 8 into every file; 0.4 raised the default to 32
                    if (!json.has("configVersion") && read.antennaStep == 8) read.antennaStep = Antenna.STEP;
                    // up to version 5 the default hearing range was 4 blocks; 2.4 raised it to 10
                    int version = json.has("configVersion") ? json.get("configVersion").getAsInt() : 0;
                    if (version < 6 && read.hearingBase == 4) read.hearingBase = HEARING_BASE;
                    read.configVersion = Values.VERSION;
                    values = read;
                }
            }
            Files.writeString(file, GSON.toJson(values));
        } catch (IOException | RuntimeException e) {
            WorldRadio.LOGGER.warn("Could not read {}, using defaults: {}", file, e.toString());
        }
    }
}
