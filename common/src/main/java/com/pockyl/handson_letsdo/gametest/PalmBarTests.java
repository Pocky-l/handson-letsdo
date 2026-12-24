package com.pockyl.handson_letsdo.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.state.SlotRef;
import com.pockyl.handson_letsdo.HandsOnConfig;
import com.pockyl.handson_letsdo.HandsOnLetsDo;
import com.pockyl.handson_letsdo.station.Dish;
import com.pockyl.handson_letsdo.station.PalmBar;
import com.pockyl.handson_letsdo.station.PalmBarLogic;
import com.pockyl.handson_letsdo.station.PalmBarRecipes;
import com.pockyl.handson_letsdo.station.PalmBarStation;
import com.pockyl.handson_letsdo.station.Swings;

import java.util.List;

/**
 * The palm bar's rules against a real bar of Beach Party (1.21.1): what lies at the station is the bar's own list, a swing is its own
 * shake, and used by hand without the station it goes on with what the station left. They pass at once without Beach Party.
 */
public final class PalmBarTests {
    private static final BlockPos AT = new BlockPos(1, 2, 1);

    private PalmBarTests() {
    }

    private record Setup(TestStation station, PalmBarLogic logic, PalmBar bar, BlockEntity entity, Player cook) {
    }

    private static Setup bar(GameTestHelper helper) {
        helper.setBlock(AT, PalmBarStation.BAR.get());
        BlockPos pos = helper.absolutePos(AT);
        TestStation station = new TestStation(helper.getLevel(), pos, PalmBarStation.TYPE);
        BlockEntity entity = helper.getLevel().getBlockEntity(pos);
        PalmBar bar = PalmBar.of(entity);
        helper.assertTrue(bar != null, "Beach Party's palm bar is the bar the station was made for");
        PalmBarLogic logic = new PalmBarLogic(station);
        Player cook = helper.makeMockPlayer(GameType.SURVIVAL);
        cook.getInventory().clearContent();
        station.users.add(cook);
        logic.onOpen(station, cook);
        return new Setup(station, logic, bar, entity, cook);
    }

    private static boolean withoutBeachParty(GameTestHelper helper) {
        if (HandsOnLetsDo.has(PalmBarStation.MOD_ID) && Diegesis.stationType(PalmBarStation.ID).isPresent() && isShakenByHand()) {
            return false;
        }
        helper.succeed();
        return true;
    }

    /** Before 2.1.6 Beach Party's bar had a menu, which it keeps. */
    private static boolean isShakenByHand() {
        return BuiltInRegistries.BLOCK.containsKey(PalmBarStation.GLASS_BLOCK);
    }

    private static Item beachParty(String name) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(PalmBarStation.MOD_ID, name));
    }

    private static Dish using(GameTestHelper helper, Item item) {
        return PalmBarRecipes.all(helper.getLevel()).stream()
                .filter(dish -> dish.ingredients().stream().anyMatch(it -> it.test(new ItemStack(item)))).findFirst().orElseThrow();
    }

    /** The cocktail that takes a bucket of milk and honeycomb. */
    private static Dish honey(GameTestHelper helper) {
        return using(helper, Items.HONEYCOMB);
    }

    private static SlotRef place(int index) {
        return SlotRef.of(PalmBarStation.INGREDIENTS, index);
    }

    /** Lays {@code sets} of a cocktail's ingredients out through the station's slots, the last ingredient first. */
    private static void lay(Setup setup, Dish dish, int sets) {
        for (int i = dish.ingredients().size() - 1; i >= 0; i--) {
            ItemStack stack = dish.ingredients().get(i).getItems()[0].copy();
            stack.setCount(Math.min(sets, stack.getMaxStackSize()));
            setup.station.state().setItem(place(setup.bar.ingredients().size()), stack);
        }
    }

    private static void act(Setup setup, String action) {
        setup.logic.onCustomAction(setup.station, setup.cook, action, new CompoundTag());
    }

    private static boolean hasGlass(GameTestHelper helper) {
        return BuiltInRegistries.BLOCK.getKey(helper.getBlockState(AT.above()).getBlock()).equals(PalmBarStation.GLASS_BLOCK);
    }

    /** Right-clicks a block with an empty hand as the game does it, past the station. */
    private static void useByHand(GameTestHelper helper, Player player, BlockPos at) {
        BlockPos pos = helper.absolutePos(at);
        BlockState state = helper.getLevel().getBlockState(pos);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        if (!state.useItemOn(player.getMainHandItem(), helper.getLevel(), player, InteractionHand.MAIN_HAND, hit).consumesAction()) {
            state.useWithoutItem(helper.getLevel(), player, hit);
        }
    }

    /** Several slots written in one go keep their places, whatever order the bar's own list takes meanwhile: nothing turns into another. */
    public static void slotsKeepTheirPlacesWithinAnAction(GameTestHelper helper) {
        if (withoutBeachParty(helper)) {
            return;
        }
        Setup setup = bar(helper);
        setup.station.state().setItem(place(0), new ItemStack(Items.MILK_BUCKET));
        // The honeycomb is the cocktail's first ingredient: the bar's list puts it in front of the milk.
        setup.station.state().setItem(place(2), new ItemStack(Items.HONEYCOMB, 16));
        helper.assertTrue(setup.station.state().getItem(place(0)).is(Items.MILK_BUCKET), "the milk's place is still the milk's");
        setup.station.state().setItem(place(1), new ItemStack(Items.ICE, 4));
        helper.assertTrue(setup.station.state().getItem(place(2)).is(Items.HONEYCOMB), "the honeycomb's place is still the honeycomb's");
        helper.assertTrue(setup.bar.ingredients().stream().mapToInt(ItemStack::getCount).sum() == 21, "nothing is lost or doubled");
        helper.assertTrue(!setup.bar.matched().isEmpty(), "the bar knows the cocktail");
        setup.station.state().setItem(place(0), ItemStack.EMPTY);
        setup.station.state().setItem(place(1), ItemStack.EMPTY);
        helper.assertTrue(setup.bar.ingredients().size() == 1 && setup.bar.ingredients().get(0).is(Items.HONEYCOMB), "the honeycomb is what is left");
        helper.succeed();
    }

    /** What lies there already is not laid a second time beside it: no cocktail wants it twice, and the bar could not be shaken. */
    public static void anIngredientIsNotLaidTwice(GameTestHelper helper) {
        if (withoutBeachParty(helper)) {
            return;
        }
        Setup setup = bar(helper);
        lay(setup, honey(helper), 1);
        helper.assertFalse(setup.logic.mayPlace(setup.station, setup.cook, place(3), new ItemStack(Items.MILK_BUCKET)), "no second milk in another place");
        for (int i = 0; i < 3; i++) {
            ItemStack there = setup.station.state().getItem(place(i));
            helper.assertTrue(setup.logic.mayPlace(setup.station, setup.cook, place(i), there.copy()), "more of it goes onto its own stack");
        }
        helper.succeed();
    }

    /**
     * The bar is a station exactly when Beach Party is installed, and so is the unseen glass Beach Party stands over it; its clients see
     * what it holds. With something else on its counter, sneaking, or with what an older world's bar still holds, it keeps its own use.
     */
    public static void thePalmBarIsAStationOnlyWithBeachParty(GameTestHelper helper) {
        boolean installed = HandsOnLetsDo.has(PalmBarStation.MOD_ID) && HandsOnConfig.palmBar();
        helper.assertTrue(Diegesis.stationType(PalmBarStation.ID).isPresent() == installed,
                "the palm bar's station exists with Beach Party and only with it");
        if (installed && !isShakenByHand()) {
            helper.assertTrue(Diegesis.stationFor(PalmBarStation.BAR.get().defaultBlockState()).isEmpty(), "a bar with a menu keeps it");
        }
        if (!installed || !isShakenByHand()) {
            helper.succeed();
            return;
        }
        Setup setup = bar(helper);
        BlockPos pos = setup.station.pos();
        BlockState state = helper.getLevel().getBlockState(pos);
        helper.assertTrue(Diegesis.stationFor(state).filter(type -> type == PalmBarStation.TYPE).isPresent(), "the bar opens its station");
        helper.assertTrue(PalmBarStation.isCounterFree(helper.getLevel(), pos) && !hasGlass(helper), "an empty counter is free");
        setup.station.state().setItem(place(0), new ItemStack(Items.ICE, 3));
        helper.assertTrue(hasGlass(helper), "Beach Party's glass stands over a bar that holds something");
        BlockState glass = helper.getLevel().getBlockState(pos.above());
        helper.assertTrue(Diegesis.stationFor(glass).filter(type -> type == PalmBarStation.TYPE).isPresent()
                && PalmBarStation.TYPE.anchor().resolve(helper.getLevel(), pos.above(), glass).equals(pos), "a click on the glass is one on the bar");
        helper.assertTrue(PalmBarStation.isCounterFree(helper.getLevel(), pos), "and leaves the counter free");
        BlockEntity copy = ((EntityBlock) state.getBlock()).newBlockEntity(pos, state);
        copy.loadWithComponents(setup.entity.getUpdateTag(helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
        PalmBar seen = PalmBar.of(copy);
        helper.assertTrue(seen != null && seen.ingredients().size() == 1 && seen.ingredients().get(0).getCount() == 3, "a client's copy shows the ice");
        helper.assertTrue(PalmBarStation.opens(setup.cook, pos, state), "a click opens it");
        setup.cook.setShiftKeyDown(true);
        helper.assertFalse(PalmBarStation.opens(setup.cook, pos, state), "a sneaking one does not");
        setup.cook.setShiftKeyDown(false);
        CompoundTag old = new CompoundTag();
        net.minecraft.world.ContainerHelper.saveAllItems(old, net.minecraft.core.NonNullList.of(ItemStack.EMPTY, new ItemStack(Items.ICE)),
                helper.getLevel().registryAccess());
        setup.entity.loadWithComponents(old, helper.getLevel().registryAccess());
        helper.assertTrue(setup.bar.hasLeftovers() && !PalmBarStation.opens(setup.cook, pos, state), "an older world's bar gives its items back first");
        helper.setBlock(AT, Blocks.AIR);
        helper.setBlock(AT, PalmBarStation.BAR.get());
        helper.setBlock(AT.above(), Blocks.LANTERN);
        helper.assertFalse(PalmBarStation.isCounterFree(helper.getLevel(), pos), "a lantern takes the counter");
        helper.succeed();
    }

    /**
     * The shaker's swings make the cocktail through the bar's own shakes, one each half second whatever the hand does; one of each
     * ingredient is used, the bucket and the cocktail go to the cook, and the glass over the bar goes with it.
     */
    public static void theShakerMakesTheCocktail(GameTestHelper helper) {
        if (withoutBeachParty(helper)) {
            return;
        }
        Setup setup = bar(helper);
        Dish honey = honey(helper);
        lay(setup, honey, 1);
        for (int i = 0; i < 20; i++) {
            act(setup, PalmBarStation.ACTION_SWING);
        }
        helper.assertTrue(setup.bar.shakes() == 1 && setup.bar.cocktail().isEmpty(), "swings within one tick are one shake");
        helper.assertTrue(!setup.logic.mayTake(setup.station, setup.cook, place(0))
                && !setup.logic.mayPlace(setup.station, setup.cook, place(0), new ItemStack(Items.ICE)), "what is in the shaker stays in it");
        for (int i = 1; i < PalmBarStation.SWINGS; i++) {
            helper.runAfterDelay((long) i * PalmBarStation.LEAST_SWING_TICKS, () -> act(setup, PalmBarStation.ACTION_SWING));
        }
        long last = (PalmBarStation.SWINGS - 1L) * PalmBarStation.LEAST_SWING_TICKS;
        helper.runAfterDelay(last - 1, () -> helper.assertTrue(setup.bar.cocktail().isEmpty(), "one swing less makes none"));
        helper.runAfterDelay(last + 1, () -> {
            helper.assertTrue(setup.bar.cocktail().is(honey.result().getItem()) && setup.bar.cocktail().getCount() == honey.result().getCount(),
                    "the last shake makes one cocktail");
            helper.assertTrue(setup.bar.ingredients().isEmpty(), "its ingredients are used and nothing is left lying");
            helper.assertTrue(setup.cook.getInventory().countItem(Items.BUCKET) == 1, "the empty bucket went to the cook");
            helper.assertTrue(setup.station.effects.equals(List.of(PalmBarStation.EFFECT_MIXED)) && hasGlass(helper), "it is poured");
            act(setup, PalmBarStation.ACTION_TAKE);
            helper.assertTrue(setup.bar.cocktail().isEmpty() && setup.cook.getInventory().countItem(honey.result().getItem()) == 1,
                    "the cocktail goes to the cook");
            helper.assertFalse(hasGlass(helper), "and the bar is empty for Beach Party too");
            helper.succeed();
        });
    }

    /** A cook who goes on shaking makes one after the other of what lies there; every bottle of the stack comes back. */
    public static void everyBottleComesBack(GameTestHelper helper) {
        if (withoutBeachParty(helper)) {
            return;
        }
        Setup setup = bar(helper);
        Dish coconut = using(helper, Items.HONEY_BOTTLE);
        lay(setup, coconut, 3);
        helper.onEachTick(() -> act(setup, PalmBarStation.ACTION_SWING));
        helper.succeedWhen(() -> {
            helper.assertTrue(setup.bar.cocktail().getCount() == 3 * coconut.result().getCount(), "three cocktails are shaken");
            helper.assertTrue(setup.cook.getInventory().countItem(Items.GLASS_BOTTLE) == 3, "all three bottles went to the cook");
            helper.assertTrue(setup.bar.ingredients().isEmpty(), "nothing is left lying");
            helper.assertTrue(setup.station.effects.size() == 3, "each was poured");
        });
    }

    /** After a cocktail the shaker pours: a swing meanwhile does not begin the next one. */
    public static void noSwingCountsWhileItPours(GameTestHelper helper) {
        if (withoutBeachParty(helper)) {
            return;
        }
        Setup setup = bar(helper);
        lay(setup, using(helper, Items.MELON_SLICE), 2);
        long[] poured = {-1L};
        helper.onEachTick(() -> {
            act(setup, PalmBarStation.ACTION_SWING);
            long now = helper.getLevel().getGameTime();
            if (poured[0] < 0L && !setup.bar.cocktail().isEmpty()) {
                poured[0] = now;
            }
            if (poured[0] >= 0L && now - poured[0] < PalmBarStation.POUR_TICKS) {
                helper.assertTrue(setup.bar.shakes() == 0, "no shake while the shaker pours");
            }
        });
        helper.succeedWhen(() -> helper.assertTrue(poured[0] >= 0L && setup.bar.shakes() > 0, "then the next one is begun"));
    }

    /** Without the station the bar goes on by Beach Party's own hand with what lies there, and keeps the rest of the stacks. */
    public static void theBarsOwnUseGoesOnWithTheStacks(GameTestHelper helper) {
        if (withoutBeachParty(helper)) {
            return;
        }
        Setup setup = bar(helper);
        Dish coconut = using(helper, Items.HONEY_BOTTLE);
        lay(setup, coconut, 3);
        act(setup, PalmBarStation.ACTION_SWING);
        setup.station.users.clear();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.getInventory().clearContent();
        for (int i = 1; i < PalmBar.SHAKES; i++) {
            helper.runAfterDelay((long) i * PalmBar.SHAKE_TICKS, () -> useByHand(helper, player, AT.above()));
        }
        helper.runAfterDelay((PalmBar.SHAKES + 1L) * PalmBar.SHAKE_TICKS, () -> {
            helper.assertTrue(setup.bar.cocktail().is(coconut.result().getItem()), "Beach Party's clicks finish the cocktail begun");
            helper.assertTrue(player.getInventory().countItem(Items.GLASS_BOTTLE) == 1, "one bottle comes back for the one used");
            helper.assertTrue(setup.bar.ingredients().size() == 3 && setup.bar.ingredients().stream().allMatch(stack -> stack.getCount() == 2),
                    "two of each stay: " + setup.bar.ingredients());
            // The bar answers an empty hand only, and the bottle came into it.
            player.getInventory().clearContent();
            useByHand(helper, player, AT.above());
            helper.assertTrue(setup.bar.cocktail().isEmpty() && player.getInventory().countItem(coconut.result().getItem()) == 1, "a click takes it");
            player.getInventory().clearContent();
            player.setShiftKeyDown(true);
            useByHand(helper, player, AT.above());
            helper.assertTrue(setup.bar.ingredients().size() == 2 && player.getInventory().getItem(player.getInventory().selected).getCount() == 2,
                    "a sneaking one takes the last stack back");
            helper.succeed();
        });
    }

    /** A bar broken with stacks and cocktails on it drops all of them, once. */
    public static void aBrokenBarDropsWhatLiesOnIt(GameTestHelper helper) {
        if (withoutBeachParty(helper)) {
            return;
        }
        Setup setup = bar(helper);
        lay(setup, using(helper, Items.MELON_SLICE), 5);
        setup.bar.setCocktail(new ItemStack(beachParty("melon_cocktail"), 2));
        helper.setBlock(AT, Blocks.AIR);
        helper.runAfterDelay(2, () -> {
            List<ItemEntity> dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(AT)).inflate(3.0));
            int items = dropped.stream().map(ItemEntity::getItem).filter(stack -> !stack.is(PalmBarStation.BAR.get().asItem()))
                    .mapToInt(ItemStack::getCount).sum();
            helper.assertTrue(items == 17, "three stacks of five and two cocktails, got " + items);
            helper.assertBlockPresent(Blocks.AIR, AT.above());
            helper.succeed();
        });
    }

    /**
     * The ingredients go in in any order, only what makes a cocktail with the rest; the bar's list always has its cocktail's first one
     * in front, so that Beach Party reads it. A pick in the book lays a cocktail out beside what lies there.
     */
    public static void theBarTakesWhatCocktailsUse(GameTestHelper helper) {
        if (withoutBeachParty(helper)) {
            return;
        }
        Setup setup = bar(helper);
        Player player = setup.cook;
        helper.assertTrue(setup.logic.mayPlace(setup.station, player, place(0), new ItemStack(Items.ICE)), "ice goes in");
        helper.assertFalse(setup.logic.mayPlace(setup.station, player, place(0), new ItemStack(Items.COBBLESTONE)), "cobblestone does not");
        helper.assertFalse(setup.logic.mayPlace(setup.station, player, PalmBarStation.COCKTAIL_SLOT, new ItemStack(Items.ICE)),
                "nothing is laid into the glass");
        setup.station.state().setItem(place(2), new ItemStack(Items.ICE));
        setup.logic.tick(setup.station);
        helper.assertTrue(setup.station.state().getItem(place(0)).is(Items.ICE), "the bar's list has no gaps");
        helper.assertTrue(setup.logic.mayPlace(setup.station, player, place(1), new ItemStack(Items.MELON_SLICE)), "a melon goes with ice");
        setup.station.state().setItem(place(1), new ItemStack(Items.MELON_SLICE));
        setup.logic.tick(setup.station);
        helper.assertTrue(setup.bar.ingredients().get(0).is(Items.MELON_SLICE) && setup.bar.ingredients().get(1).is(Items.ICE), "and lies in front of it");
        helper.assertFalse(setup.logic.mayPlace(setup.station, player, place(2), new ItemStack(Items.HONEYCOMB)), "honeycomb goes with no melon");
        helper.assertTrue(setup.logic.mayPlace(setup.station, player, place(0), new ItemStack(Items.HONEYCOMB)), "but in its place");
        setup.station.state().setItem(place(0), ItemStack.EMPTY);
        setup.logic.tick(setup.station);
        helper.assertTrue(setup.bar.ingredients().size() == 1 && setup.station.state().getItem(place(0)).is(Items.ICE), "the melon is taken back");
        Dish honey = honey(helper);
        honey.ingredients().forEach(it -> player.getInventory().add(it.getItems()[0].copy()));
        CompoundTag pick = new CompoundTag();
        pick.putString(PalmBarStation.RECIPE, honey.id().toString());
        setup.logic.onCustomAction(setup.station, player, PalmBarStation.ACTION_FILL, pick);
        helper.assertTrue(PalmBarRecipes.making(setup.bar).is(honey.result().getItem()), "the page's cocktail lies ready: " + setup.bar.ingredients());
        helper.assertTrue(player.getInventory().isEmpty(), "laid out from the inventory");
        setup.bar.setCocktail(new ItemStack(beachParty("melon_cocktail")));
        helper.assertTrue(PalmBarRecipes.making(setup.bar).isEmpty(), "another cocktail in the glass has to be taken first");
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
