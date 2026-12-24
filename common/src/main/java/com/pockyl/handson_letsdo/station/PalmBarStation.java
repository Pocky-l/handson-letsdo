package com.pockyl.handson_letsdo.station;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.state.SlotRef;
import com.pockyl.diegesis.api.state.SlotRules;
import com.pockyl.diegesis.api.state.StationSchema;
import com.pockyl.diegesis.api.state.TankSpec;
import com.pockyl.diegesis.api.station.StationType;
import com.pockyl.handson_letsdo.HandsOnConfig;
import com.pockyl.handson_letsdo.HandsOnLetsDo;

import java.util.List;
import java.util.function.Supplier;

/**
 * Beach Party's palm bar (1.21.1) as a station: the ingredients of a cocktail go into a shaker on the counter, the cook takes the
 * shaker and shakes it, and pours the cocktail into its glass. The slots are windows on what the bar itself holds and its own shake
 * makes the cocktail. The block stays as it is: the scene stands on its counter, for everybody near it, in place of the glass Beach
 * Party draws there, and only while nothing else stands there.
 */
public final class PalmBarStation {
    public static final String MOD_ID = "beachparty";
    public static final ResourceLocation ID = HandsOnLetsDo.id("palm_bar");
    public static final ResourceLocation BAR_BLOCK = ResourceLocation.fromNamespaceAndPath(MOD_ID, "palm_bar");
    /** The unseen block Beach Party stands over a bar that holds something. */
    public static final ResourceLocation GLASS_BLOCK = ResourceLocation.fromNamespaceAndPath(MOD_ID, "palm_bar_glass");

    /** The four ingredients, in the bar's own order. */
    public static final String INGREDIENTS = "ingredients";
    public static final int MOST_INGREDIENTS = 4;
    /** The cocktails that wait: they stand on the counter as one glass. */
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

    public static final Supplier<Block> BAR = () -> BuiltInRegistries.BLOCK.get(BAR_BLOCK);

    public static final StationSchema SCHEMA = StationSchema.builder()
            .slots(INGREDIENTS, MOST_INGREDIENTS, SlotRules.DEFAULT.kept())
            .slots(COCKTAIL, 1, SlotRules.DEFAULT.kept().accepts(stack -> false))
            .tank(DRINK, TankSpec.of(1))
            .build();

    /**
     * The bar is worked from any side: the scene faces the cook, and the code turns what stands on it to the way the block stands. A
     * click on Beach Party's unseen glass over the bar is one on the bar.
     */
    public static final StationType TYPE = Diegesis.station(ID)
            .blocks(PalmBarStation::blocks)
            .anchor((level, pos, state) -> isGlass(state) ? pos.below() : pos)
            .schema(SCHEMA)
            .logic(PalmBarLogic::new)
            .orientation(StationType.Orientation.PLAYER)
            .openWhen(PalmBarStation::opens)
            .idleLogic()
            .build();

    private PalmBarStation() {
    }

    /** With Beach Party installed and the station left on in the config; otherwise the bar keeps its own use. */
    public static void register() {
        if (HandsOnLetsDo.has(MOD_ID) && HandsOnConfig.palmBar()) {
            Diegesis.register(TYPE);
        }
    }

    /**
     * The bar and the glass over it; null while they are not registered yet. Before 2.1.6 Beach Party had no such glass and its bar a
     * menu: it keeps that.
     */
    private static List<Block> blocks() {
        if (!BuiltInRegistries.BLOCK.containsKey(BAR_BLOCK)) {
            return null;
        }
        return BuiltInRegistries.BLOCK.containsKey(GLASS_BLOCK) ? List.of(BAR.get(), BuiltInRegistries.BLOCK.get(GLASS_BLOCK)) : List.of();
    }

    public static boolean isBar(BlockEntity entity) {
        return BuiltInRegistries.BLOCK.getKey(entity.getBlockState().getBlock()).equals(BAR_BLOCK);
    }

    private static boolean isGlass(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).equals(GLASS_BLOCK);
    }

    /**
     * Whether the counter is free for the shaker: nothing over the bar but Beach Party's own unseen glass. With a lamp or a wall there
     * the bar keeps its own use, which waits for room too.
     */
    public static boolean isCounterFree(BlockGetter level, BlockPos bar) {
        BlockPos above = bar.above();
        BlockState state = level.getBlockState(above);
        return isGlass(state) || state.canBeReplaced() && state.getShape(level, above).isEmpty();
    }

    /**
     * Sneaking keeps the bar's own use; so does a bar this mod does not know, one whose counter is taken, and one that still has to give
     * back what it held in an older world.
     */
    public static boolean opens(Player player, BlockPos pos, BlockState state) {
        if (player.isSecondaryUseActive() || !isCounterFree(player.level(), pos)) {
            return false;
        }
        PalmBar bar = PalmBar.of(player.level().getBlockEntity(pos));
        return bar != null && !bar.hasLeftovers();
    }
}
