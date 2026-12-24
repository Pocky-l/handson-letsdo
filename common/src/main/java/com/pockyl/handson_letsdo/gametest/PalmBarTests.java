package com.pockyl.handson_letsdo.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.state.SlotRef;
import com.pockyl.handson_letsdo.HandsOnConfig;
import com.pockyl.handson_letsdo.HandsOnLetsDo;
import com.pockyl.handson_letsdo.station.CauldronTold;
import com.pockyl.handson_letsdo.station.Dish;
import com.pockyl.handson_letsdo.station.PalmBar;
import com.pockyl.handson_letsdo.station.PalmBarLogic;
import com.pockyl.handson_letsdo.station.PalmBarRecipes;
import com.pockyl.handson_letsdo.station.PalmBarStation;
import com.pockyl.handson_letsdo.station.Swings;

import java.util.List;

/**
 * The palm bar's rules against a real bar of Beach Party: the ingredients lie in the bar's own slots, its own tick makes the cocktail,
 * and while a cook is at it that waits for the shaker. They pass at once without Beach Party.
 */
public final class PalmBarTests {
    private static final BlockPos AT = new BlockPos(1, 2, 1);

    private PalmBarTests() {
    }

    private record Setup(TestStation station, PalmBarLogic logic, PalmBar bar, BlockEntity entity) {
        Container container() {
            return bar.container();
        }
    }

    private static Setup bar(GameTestHelper helper) {
        helper.setBlock(AT, PalmBarStation.BAR.get());
        BlockPos pos = helper.absolutePos(AT);
        TestStation station = new TestStation(helper.getLevel(), pos, PalmBarStation.TYPE);
        BlockEntity entity = helper.getLevel().getBlockEntity(pos);
        PalmBar bar = PalmBar.of(entity);
        helper.assertTrue(bar != null, "Beach Party's palm bar is the bar the station was made for");
        return new Setup(station, new PalmBarLogic(station), bar, entity);
    }

    private static boolean withoutBeachParty(GameTestHelper helper) {
        if (HandsOnLetsDo.has(PalmBar.MOD_ID)) {
            return false;
        }
        helper.succeed();
        return true;
    }

    private static void attend(GameTestHelper helper, Setup setup, Player player) {
        setup.station.users.add(player);
        setup.logic.onOpen(setup.station, player);
        helper.onEachTick(() -> setup.logic.tick(setup.station));
    }

    @SuppressWarnings("removal")
    private static Item cocktail(String name) {
        return BuiltInRegistries.ITEM.get(new ResourceLocation(PalmBar.MOD_ID, name));
    }

    /** The cocktail that takes a bucket of milk and honeycomb. */
    private static Dish honey(GameTestHelper helper) {
        return PalmBarRecipes.all(helper.getLevel()).stream()
                .filter(dish -> dish.ingredients().stream().anyMatch(it -> it.test(new ItemStack(Items.HONEYCOMB)))).findFirst().orElseThrow();
    }

    /** Lays {@code sets} of a cocktail's ingredients into the bar's own slots. */
    private static void lay(Setup setup, Dish dish, int sets) {
        for (int i = 0; i < dish.ingredients().size(); i++) {
            ItemStack stack = dish.ingredients().get(i).getItems()[0].copy();
            stack.setCount(Math.min(sets, stack.getMaxStackSize()));
            setup.container().setItem(PalmBar.FIRST_INGREDIENT + i, stack);
        }
    }

    private static void swing(Setup setup, Player player) {
        setup.logic.onCustomAction(setup.station, player, PalmBarStation.ACTION_SWING, new CompoundTag());
    }

    /**
     * The bar is a station exactly when Beach Party is installed; it tells its clients what it holds, and does not save that it did.
     * With something standing on its counter it keeps its menu.
     */
    public static void thePalmBarIsAStationOnlyWithBeachParty(GameTestHelper helper) {
        boolean installed = HandsOnLetsDo.has(PalmBar.MOD_ID);
        helper.assertTrue(Diegesis.stationType(PalmBarStation.ID).isPresent() == (installed && HandsOnConfig.palmBar()),
                "the palm bar's station exists with Beach Party and only with it");
        if (!installed) {
            helper.succeed();
            return;
        }
        Setup setup = bar(helper);
        BlockState state = helper.getLevel().getBlockState(setup.station.pos());
        helper.assertTrue(Diegesis.stationFor(state).filter(type -> type == PalmBarStation.TYPE).isPresent(), "the bar opens its station");
        setup.container().setItem(PalmBar.FIRST_INGREDIENT, new ItemStack(Items.ICE, 3));
        BlockEntity copy = ((EntityBlock) state.getBlock()).newBlockEntity(setup.station.pos(), state);
        copy.load(setup.entity.getUpdateTag());
        PalmBar seen = PalmBar.of(copy);
        helper.assertTrue(seen != null && seen.container().getItem(PalmBar.FIRST_INGREDIENT).getCount() == 3
                && ((CauldronTold) copy).handson$told(), "a client's copy shows the ice, and that it was told");
        helper.assertFalse(setup.entity.saveWithoutMetadata().contains("HandsOnTold"), "that is not saved with the block");
        helper.assertTrue(PalmBarStation.isCounterFree(helper.getLevel(), setup.station.pos()), "an empty counter is free");
        helper.setBlock(AT.above(), Blocks.LANTERN);
        helper.assertFalse(PalmBarStation.isCounterFree(helper.getLevel(), setup.station.pos()), "a lantern takes the counter");
        helper.succeed();
    }

    /** With nobody at it the bar shakes by itself, Beach Party's way, and leaves the bucket in its slot. */
    public static void anUnattendedBarShakesByItself(GameTestHelper helper) {
        if (withoutBeachParty(helper)) {
            return;
        }
        Setup setup = bar(helper);
        lay(setup, honey(helper), 1);
        helper.succeedWhen(() -> {
            helper.assertTrue(setup.bar.cocktail().is(honey(helper).result().getItem()), "the honey cocktail is made by itself");
            helper.assertTrue(setup.container().countItem(Items.BUCKET) == 1, "and its bucket stays at the bar");
        });
    }

    /**
     * With a cook at it the bar waits; the shaker's swings make the cocktail, one of each ingredient is used and the bucket goes to
     * the cook. Swings that come faster than one in half a second do not count.
     */
    public static void theShakerMakesTheCocktail(GameTestHelper helper) {
        if (withoutBeachParty(helper)) {
            return;
        }
        Setup setup = bar(helper);
        Player player = helper.makeMockPlayer();
        attend(helper, setup, player);
        lay(setup, honey(helper), 1);
        helper.runAfterDelay(70, () -> {
            helper.assertTrue(setup.bar.cocktail().isEmpty() && setup.bar.time() == 0, "the bar waits for the shaker");
            for (int i = 0; i < 3 * PalmBarStation.SWINGS; i++) {
                swing(setup, player);
            }
            helper.assertTrue(setup.bar.cocktail().isEmpty(), "swings within one tick are one swing");
        });
        for (int i = 1; i < PalmBarStation.SWINGS; i++) {
            helper.runAfterDelay(70 + (long) i * PalmBarStation.LEAST_SWING_TICKS, () -> swing(setup, player));
        }
        long last = 70 + (PalmBarStation.SWINGS - 1L) * PalmBarStation.LEAST_SWING_TICKS;
        helper.runAfterDelay(last - 1, () -> helper.assertTrue(setup.bar.cocktail().isEmpty(), "one swing less makes none"));
        helper.runAfterDelay(last + 1, () -> {
            helper.assertTrue(setup.bar.cocktail().getCount() == honey(helper).result().getCount(), "the last swing makes one cocktail");
            helper.assertTrue(setup.bar.ingredients().stream().allMatch(ItemStack::isEmpty), "its ingredients are used and nothing is left lying");
            helper.assertTrue(player.getInventory().countItem(Items.BUCKET) == 1, "the empty bucket went to the cook");
            setup.logic.onCustomAction(setup.station, player, PalmBarStation.ACTION_TAKE, new CompoundTag());
            helper.assertTrue(setup.bar.cocktail().isEmpty() && player.getInventory().countItem(honey(helper).result().getItem()) == 1,
                    "the cocktail goes to the cook");
            helper.succeed();
        });
    }

    /** Every bottle of a stack comes back to the cook as its honey is used, not only the last one. */
    public static void everyBottleComesBack(GameTestHelper helper) {
        if (withoutBeachParty(helper)) {
            return;
        }
        Setup setup = bar(helper);
        Player player = helper.makeMockPlayer();
        attend(helper, setup, player);
        Dish coconut = PalmBarRecipes.all(helper.getLevel()).stream()
                .filter(dish -> dish.ingredients().stream().anyMatch(it -> it.test(new ItemStack(Items.HONEY_BOTTLE)))).findFirst().orElseThrow();
        lay(setup, coconut, 3);
        helper.onEachTick(() -> swing(setup, player));
        helper.succeedWhen(() -> {
            helper.assertTrue(setup.bar.cocktail().getCount() == 3 * coconut.result().getCount(), "three cocktails are shaken");
            helper.assertTrue(player.getInventory().countItem(Items.GLASS_BOTTLE) == 3, "all three bottles went to the cook");
            helper.assertTrue(setup.bar.ingredients().stream().allMatch(ItemStack::isEmpty), "nothing is left lying");
        });
    }

    /** A cook who leaves in the middle leaves the cocktail to the bar, which finishes it by itself. */
    public static void theBarFinishesWhatTheCookLeaves(GameTestHelper helper) {
        if (withoutBeachParty(helper)) {
            return;
        }
        Setup setup = bar(helper);
        Player player = helper.makeMockPlayer();
        attend(helper, setup, player);
        lay(setup, honey(helper), 1);
        helper.runAfterDelay(3, () -> swing(setup, player));
        helper.runAfterDelay(6, () -> {
            helper.assertTrue(setup.bar.time() > 0, "the swing counts");
            setup.station.users.clear();
        });
        helper.succeedWhen(() -> helper.assertTrue(!setup.bar.cocktail().isEmpty(), "the bar finishes the cocktail"));
    }

    /** The slots are the bar's own, take only what a cocktail uses, and a pick in the book lays a cocktail out. */
    public static void theBarTakesWhatCocktailsUse(GameTestHelper helper) {
        if (withoutBeachParty(helper)) {
            return;
        }
        Setup setup = bar(helper);
        Player player = helper.makeMockPlayer();
        SlotRef first = SlotRef.of(PalmBarStation.INGREDIENTS, 0);
        helper.assertTrue(setup.logic.mayPlace(setup.station, player, first, new ItemStack(Items.ICE)), "ice goes in");
        helper.assertFalse(setup.logic.mayPlace(setup.station, player, first, new ItemStack(Items.COBBLESTONE)), "cobblestone does not");
        helper.assertFalse(setup.logic.mayPlace(setup.station, player, PalmBarStation.COCKTAIL_SLOT, new ItemStack(Items.ICE)),
                "nothing is laid into the glass");
        Dish honey = honey(helper);
        honey.ingredients().forEach(it -> player.getInventory().add(it.getItems()[0].copy()));
        CompoundTag pick = new CompoundTag();
        pick.putString(PalmBarStation.RECIPE, honey.id().toString());
        setup.logic.onCustomAction(setup.station, player, PalmBarStation.ACTION_FILL, pick);
        helper.assertTrue(PalmBarRecipes.making(helper.getLevel(), setup.bar).is(honey.result().getItem()), "the page's cocktail lies ready");
        helper.assertTrue(player.getInventory().isEmpty(), "laid out from the inventory");
        setup.container().setItem(PalmBar.COCKTAIL_SLOT, new ItemStack(cocktail("melon_cocktail")));
        helper.assertTrue(PalmBarRecipes.making(helper.getLevel(), setup.bar).isEmpty(), "another cocktail in the glass has to be taken first");
        helper.succeed();
    }

    /** A swing is the hand turning back, any way it shakes; a trembling hand and one that only moves on shake nothing. */
    public static void swingsAreCountedByTheirTurns(GameTestHelper helper) {
        Swings swings = new Swings();
        int counted = 0;
        for (int i = 0; i < 40; i++) {
            counted += swings.report(0.0F, 0.4F * (i % 2)) ? 1 : 0;
        }
        for (int i = 0; i < 20; i++) {
            counted += swings.report(i, 0.0F) ? 1 : 0;
        }
        helper.assertTrue(counted == 0, "trembling and moving on are no swings");
        swings.reset();
        for (int i = 0; i <= 40; i++) {
            counted += swings.report(0.0F, 4.0F * (float) Math.cos(Math.PI * i / 4.0)) ? 1 : 0;
        }
        helper.assertTrue(counted == 9, "five times up and down turn back nine times, counted " + counted);
        helper.succeed();
    }

    /** The scene has every node the code moves and shows the ingredients' slots, in the shaker. */
    public static void thePalmBarsSceneIsRead(GameTestHelper helper) {
        StationTests.sceneIsRead(helper, "palm_bar", List.of("bar", "shaker", "brew", "item_0", "item_3", "liquid_0", "liquid_3", "more_0", "more_3",
                "cap", "glass", "fill", "hand_0", "hand_3", "mouth", "badge", "dial_track", "dial", "dial_more", "preview", "book_open"),
                PalmBarStation.SCHEMA, List.of(PalmBarStation.INGREDIENTS));
        helper.succeed();
    }
}
