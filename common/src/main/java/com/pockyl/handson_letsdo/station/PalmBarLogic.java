package com.pockyl.handson_letsdo.station;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import com.pockyl.diegesis.api.state.SlotRef;
import com.pockyl.diegesis.api.state.SlotStorage;
import com.pockyl.diegesis.api.state.StationState;
import com.pockyl.diegesis.api.station.StationContext;
import com.pockyl.diegesis.api.station.StationLogic;

import java.util.ArrayList;
import java.util.List;

/**
 * The palm bar by hand. While a cook is at it the bar waits for the shaker: every swing brings its own count on by a share of the
 * cocktail, and the last one lets the bar's own tick make it. With nobody there it shakes by itself, Beach Party's way, so the menu of
 * a client without this mod works as ever. What an ingredient leaves (a bucket, a bottle) goes to the cook, so that its place is free
 * for the next one.
 */
public final class PalmBarLogic implements StationLogic {
    /** The most cocktails one pick in the book lays out with Shift. */
    private static final int FILL_MOST = 16;

    private final PalmBar bar;
    private final SlotStorage ingredients;
    private final SlotStorage cocktail;
    private List<Dish> cocktails = List.of();
    private long swungAt = Long.MIN_VALUE;
    /** When a swing last counted. */
    private long countedAt = Long.MIN_VALUE;
    private long poursUntil = Long.MIN_VALUE;

    public PalmBarLogic(StationContext station) {
        bar = PalmBar.orEmpty(station.blockEntity());
        ingredients = SlotStorage.of(bar.container(), PalmBar.FIRST_INGREDIENT, PalmBar.INGREDIENTS);
        cocktail = SlotStorage.of(bar.container(), PalmBar.COCKTAIL_SLOT, 1);
        StationState state = station.state();
        state.bindSlots(PalmBarStation.INGREDIENTS, ingredients);
        state.bindSlots(PalmBarStation.COCKTAIL, cocktail);
        cocktails = PalmBarRecipes.all(station.level());
        refresh(station);
    }

    @Override
    public void onOpen(StationContext station, Player player) {
        cocktails = PalmBarRecipes.all(station.level());
        hold(station);
        refresh(station);
    }

    @Override
    public void tick(StationContext station) {
        hold(station);
        refresh(station);
    }

    @Override
    public void onSlotChanged(StationContext station, SlotRef slot) {
        refresh(station);
    }

    /** While a cook is there, and the shaker with them, the bar's own tick waits for the shaker. It is said for two ticks: a cook who is gone holds nothing. */
    private void hold(StationContext station) {
        if (!station.level().isClientSide() && bar.isReal() && !station.users().isEmpty()
                && PalmBarStation.isCounterFree(station.level(), station.pos())) {
            bar.held().handson$waitUntil(station.level().getGameTime() + 1);
            // The bar's own tick forgets a cocktail begun when an ingredient is taken away; it does not run now.
            if (bar.time() > 0 && PalmBarRecipes.making(station.level(), bar).isEmpty()) {
                bar.setTime(0);
            }
        }
    }

    /** Only what some cocktail uses goes onto the counter. */
    @Override
    public boolean mayPlace(StationContext station, Player player, SlotRef slot, ItemStack stack) {
        return slot.group().equals(PalmBarStation.INGREDIENTS) && PalmBarRecipes.uses(cocktails, stack);
    }

    @Override
    public void onTaken(StationContext station, Player player, SlotRef slot, ItemStack stack) {
        if (slot.equals(PalmBarStation.COCKTAIL_SLOT)) {
            stack.onCraftedBy(station.level(), player, stack.getCount());
        }
    }

    @Override
    public void onCustomAction(StationContext station, Player player, String action, CompoundTag data) {
        if (!bar.isReal() || station.level().isClientSide()) {
            return;
        }
        if (PalmBarStation.ACTION_SWING.equals(action)) {
            swing(station, player);
        } else if (PalmBarStation.ACTION_TAKE.equals(action)) {
            take(station, player);
        } else if (PalmBarStation.ACTION_FILL.equals(action)) {
            ResourceLocation id = ResourceLocation.tryParse(data.getString(PalmBarStation.RECIPE));
            cocktails.stream().filter(recipe -> recipe.id().equals(id)).findFirst()
                    .ifPresent(recipe -> fill(player, recipe, data.getBoolean(PalmBarStation.ALL) ? FILL_MOST : 1));
        }
        player.getInventory().setChanged();
        refresh(station);
    }

    /** One swing of the shaker: a share of the cocktail, and with the last one the bar makes it. */
    private void swing(StationContext station, Player player) {
        Level level = station.level();
        long now = level.getGameTime();
        swungAt = now;
        if (now < poursUntil || countedAt != Long.MIN_VALUE && now >= countedAt && now - countedAt < PalmBarStation.LEAST_SWING_TICKS) {
            return;
        }
        ItemStack making = PalmBarRecipes.making(level, bar);
        if (making.isEmpty()) {
            return;
        }
        countedAt = now;
        // The bar counts whole ticks: the swings so far are read from them, so that rounding saves the cook none.
        int swings = bar.time() * PalmBarStation.SWINGS / Math.max(1, bar.total()) + 1;
        int shaken = Mth.positiveCeilDiv(bar.total() * swings, PalmBarStation.SWINGS);
        if (shaken < bar.total()) {
            bar.setTime(shaken);
            return;
        }
        List<ItemStack> before = new ArrayList<>();
        bar.ingredients().forEach(stack -> before.add(stack.copy()));
        int had = bar.cocktail().getCount();
        bar.setTime(bar.total() - 1);
        bar.held().handson$tickOnce();
        if (bar.cocktail().getCount() <= had) {
            return;
        }
        for (int i = 0; i < PalmBar.INGREDIENTS; i++) {
            ItemStack used = before.get(i);
            Item left = used.getItem().getCraftingRemainingItem();
            ItemStack lies = ingredients.get(i);
            if (left == null || used.isEmpty() || used.is(left)) {
                continue;
            }
            // The bar leaves the container of a stack's last item only; the others of the stack leave theirs to the cook too.
            if (lies.is(left)) {
                ingredients.set(i, ItemStack.EMPTY);
                player.getInventory().placeItemBackInInventory(lies.copy());
            } else if (lies.getCount() < used.getCount()) {
                player.getInventory().placeItemBackInInventory(new ItemStack(left));
            }
        }
        poursUntil = now + PalmBarStation.POUR_TICKS;
        station.effect(PalmBarStation.EFFECT_MIXED, PalmBarStation.GLASS, about(making));
    }

    /** The cocktails that wait go to the cook: into the inventory, or at their feet when it is full. */
    private void take(StationContext station, Player player) {
        ItemStack taken = bar.cocktail().copy();
        if (taken.isEmpty()) {
            return;
        }
        cocktail.set(0, ItemStack.EMPTY);
        onTaken(station, player, PalmBarStation.COCKTAIL_SLOT, taken);
        station.effect(PalmBarStation.EFFECT_TAKEN, PalmBarStation.GLASS, about(taken));
        if (!player.getInventory().add(taken) && !taken.isEmpty()) {
            player.drop(taken, false);
        }
    }

    /** A pick in the book: its ingredients go into the shaker from the inventory, to what is there of the same cocktail. */
    private void fill(Player player, Dish recipe, int sets) {
        StationRecipes.Filled filled = StationRecipes.fill(player.getInventory(), recipe.ingredients(), StationRecipes.kinds(ingredients),
                PalmBar.INGREDIENTS, sets);
        if (filled != null) {
            StationRecipes.lay(ingredients, filled.kinds(), filled.parts());
        }
    }

    private static CompoundTag about(ItemStack stack) {
        CompoundTag data = new CompoundTag();
        data.putString(PalmBarStation.ITEM, BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        return data;
    }

    private void refresh(StationContext station) {
        CompoundTag own = station.state().data();
        ItemStack making = bar.isReal() ? PalmBarRecipes.making(station.level(), bar) : ItemStack.EMPTY;
        own.putFloat(PalmBarStation.SHAKEN, making.isEmpty() ? 0.0F : Math.min(1.0F, bar.time() / (float) bar.total()));
        if (making.isEmpty()) {
            own.remove(PalmBarStation.MAKING);
        } else {
            own.putString(PalmBarStation.MAKING, BuiltInRegistries.ITEM.getKey(making.getItem()).toString());
        }
        long since = swungAt == Long.MIN_VALUE ? Long.MAX_VALUE : station.level().getGameTime() - swungAt;
        own.putBoolean(PalmBarStation.SHAKING, since >= 0 && since <= PalmBarStation.SHAKE_GAP);
        station.state().setData(own);
    }
}
