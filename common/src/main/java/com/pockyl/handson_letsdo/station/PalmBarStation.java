package com.pockyl.handson_letsdo.station;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.state.SlotRef;
import com.pockyl.diegesis.api.state.SlotRules;
import com.pockyl.diegesis.api.state.StationSchema;
import com.pockyl.diegesis.api.state.TankSpec;
import com.pockyl.diegesis.api.station.StationType;
import com.pockyl.handson_letsdo.HandsOnConfig;
import com.pockyl.handson_letsdo.HandsOnLetsDo;

import java.util.function.Supplier;

/**
 * Beach Party's palm bar as a station: the ingredients of a cocktail go into a shaker on the counter, the cook takes the shaker and
 * shakes it, and pours the cocktail into its glass. The slots are windows on the bar's own inventory and the cocktail is made by Beach
 * Party's own tick, which waits for the shaker while a cook is there. The block stays as it is: the scene stands on its counter, for
 * everybody near it, and only while nothing else stands there.
 */
public final class PalmBarStation {
    public static final ResourceLocation ID = HandsOnLetsDo.id("palm_bar");

    /** The four ingredients, the bar's own slots 1 to 4. */
    public static final String INGREDIENTS = "ingredients";
    /** The cocktails that wait, the bar's own slot 0: they stand on the counter as one glass. */
    public static final String COCKTAIL = "cocktail";
    public static final SlotRef COCKTAIL_SLOT = SlotRef.of(COCKTAIL, 0);
    /** Names the look of the liquid in the shaker and in the glass, which the clients fill; the bar keeps none, and it stays empty. */
    public static final String DRINK = "drink";

    /** Swings of the shaker a cocktail takes: about four seconds, however brisk the shaking. */
    public static final int SWINGS = 8;
    /** The server counts no swing sooner than this many ticks after the one before. */
    public static final int LEAST_SWING_TICKS = 10;
    /** While the shaker pours, this many ticks after a cocktail is made, no swing counts for the next one. */
    public static final int POUR_TICKS = 13;
    /** A shaker not swung for this many ticks is held still. */
    public static final int SHAKE_GAP = 8;

    /**
     * What the logic tells the clients in the station's data: how far the cocktail is shaken, 0 to 1; the item it becomes, absent for
     * nothing; whether a cook shakes it now.
     */
    public static final String SHAKEN = "shaken";
    public static final String MAKING = "making";
    public static final String SHAKING = "shaking";

    /** A custom action: the shaker was swung once. */
    public static final String ACTION_SWING = "swing";
    /** A custom action: the cocktails that wait go to the cook. */
    public static final String ACTION_TAKE = "take";
    /** A custom action: a cocktail picked in the book is laid out from the inventory, one or with {@link #ALL} many. */
    public static final String ACTION_FILL = "fill";
    public static final String RECIPE = "recipe";
    public static final String ALL = "all";

    /** Played for everybody who sees it: a cocktail is shaken and poured. Data: {@link #ITEM}. */
    public static final ResourceLocation EFFECT_MIXED = HandsOnLetsDo.id("bar_mixed");
    /** Played for everybody who sees it: the cocktails were taken. Data: {@link #ITEM}. */
    public static final ResourceLocation EFFECT_TAKEN = HandsOnLetsDo.id("bar_taken");
    public static final String ITEM = "item";
    public static final String GLASS = "glass";

    public static final Supplier<Block> BAR = () -> BuiltInRegistries.BLOCK.get(PalmBar.BLOCK);

    public static final StationSchema SCHEMA = StationSchema.builder()
            .slots(INGREDIENTS, PalmBar.INGREDIENTS, SlotRules.DEFAULT.kept())
            .slots(COCKTAIL, 1, SlotRules.DEFAULT.kept().accepts(stack -> false))
            .tank(DRINK, TankSpec.of(1))
            .build();

    /** The bar is worked from any side: the scene faces the cook, and the code turns what stands on it to the way the block stands. */
    public static final StationType TYPE = Diegesis.station(ID)
            .block(BAR)
            .schema(SCHEMA)
            .logic(PalmBarLogic::new)
            .orientation(StationType.Orientation.PLAYER)
            .openWhen(PalmBarStation::opens)
            .idleLogic()
            .build();

    private static boolean registered;

    private PalmBarStation() {
    }

    /** With Beach Party installed and the station left on in the config; otherwise the bar keeps its own menu. */
    public static void register() {
        if (HandsOnLetsDo.has(PalmBar.MOD_ID) && HandsOnConfig.palmBar()) {
            Diegesis.register(TYPE);
            registered = true;
        }
    }

    /** Whether the station is on: only then does the bar tell its clients what it holds. */
    public static boolean isRegistered() {
        return registered;
    }

    /** Whether the counter is free for the shaker: a bar with a glass, a lamp or a wall on it keeps its menu. */
    public static boolean isCounterFree(BlockGetter level, BlockPos bar) {
        BlockPos above = bar.above();
        return level.getBlockState(above).getShape(level, above).isEmpty();
    }

    /** Sneaking keeps the bar's own use, its menu; so does a bar this mod does not know, or one whose counter is taken. */
    private static boolean opens(Player player, BlockPos pos, BlockState state) {
        return !player.isSecondaryUseActive() && isCounterFree(player.level(), pos)
                && PalmBar.of(player.level().getBlockEntity(pos)) != null;
    }
}
