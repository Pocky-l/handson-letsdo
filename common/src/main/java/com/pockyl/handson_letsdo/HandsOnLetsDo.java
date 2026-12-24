package com.pockyl.handson_letsdo;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

import com.pockyl.handson_letsdo.station.BarrelStation;
import com.pockyl.handson_letsdo.station.BowlStation;
import com.pockyl.handson_letsdo.station.CauldronStation;
import com.pockyl.handson_letsdo.station.CookingPotStation;
import com.pockyl.handson_letsdo.station.KettleStation;
import com.pockyl.handson_letsdo.station.MeadowCauldronStation;
import com.pockyl.handson_letsdo.station.MincerStation;
import com.pockyl.handson_letsdo.station.OvenStation;
import com.pockyl.handson_letsdo.station.PalmBar;
import com.pockyl.handson_letsdo.station.PalmBarStation;
import com.pockyl.handson_letsdo.station.PressStation;

import java.nio.file.Path;
import java.util.Set;
import java.util.function.Function;

/** Constants and setup of the mod, the same on the client and the server. */
public final class HandsOnLetsDo {
    public static final String MOD_ID = "handson_letsdo";
    public static final Logger LOGGER = LogUtils.getLogger();

    /**
     * Mods whose first edition (1.x, still widely installed) is another mod under the same id: its pots, stoves and bars are not the
     * ones the stations are made for, so it keeps its own menus. The stations are for 2.x, for Bakery and Candlelight the Farm &amp;
     * Charm editions, which have pages of their own.
     */
    private static final Set<String> TWO_EDITIONS = Set.of("bakery", "candlelight", PalmBar.MOD_ID);

    private static Function<String, String> modVersion = id -> null;
    private static Path configDir = Path.of("config");

    private HandsOnLetsDo() {
    }

    @SuppressWarnings("removal")
    public static ResourceLocation id(String path) {
        return new ResourceLocation(MOD_ID, path);
    }

    /**
     * Whether the mod with this id is installed, in the edition the stations are made for: every mod of the series is optional and
     * brings its stations with it.
     */
    public static boolean has(String modId) {
        String version = modVersion.apply(modId);
        return version != null && !isFirstEdition(modId, version);
    }

    /** Whether {@code version} of this mod is its first edition, which has none of the stations' blocks. */
    public static boolean isFirstEdition(String modId, String version) {
        return TWO_EDITIONS.contains(modId) && (version.startsWith("0.") || version.startsWith("1."));
    }

    /** Where the game keeps its config files; the recipe book keeps what the player made of it there too. */
    public static Path configDir() {
        return configDir;
    }

    /**
     * Called during mod setup on both sides, with the loader's answer to "which version of this mod is installed" (null for none)
     * and its config folder. The stations are made here, the same on the server and the client.
     */
    public static void init(Function<String, String> installedVersion, Path configDirectory) {
        modVersion = installedVersion;
        configDir = configDirectory;
        HandsOnConfig.load(configDirectory);
        for (String modId : TWO_EDITIONS) {
            String version = installedVersion.apply(modId);
            if (version != null && isFirstEdition(modId, version)) {
                LOGGER.info("{} {} keeps its own menus: the stations are for 2.0 and later", modId, version);
            }
        }
        BarrelStation.register();
        CookingPotStation.register();
        OvenStation.register();
        KettleStation.register();
        CauldronStation.register();
        MeadowCauldronStation.register();
        PressStation.register();
        MincerStation.register();
        BowlStation.register();
        PalmBarStation.register();
    }
}
