package com.pockyl.handson_letsdo.station;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import com.pockyl.diegesis.api.state.SlotRef;
import com.pockyl.diegesis.api.state.SlotStorage;
import com.pockyl.diegesis.api.station.StationContext;
import com.pockyl.diegesis.api.station.StationLogic;

import java.util.ArrayList;
import java.util.List;

/**
 * The palm bar by hand. What lies on the counter is the bar's own list and a swing of the shaker is the bar's own shake, so the bar
 * counts, mixes and says what comes back, and used without the station it goes on from there. The station lays the ingredients in the
 * order the bar wants, and gives the empty containers to the cook.
 */
public final class PalmBarLogic implements StationLogic {
    /** The most cocktails one pick in the book lays out with Shift. */
    private static final int FILL_MOST = 16;

    private final PalmBar bar;
    private final boolean client;
    private List<Dish> cocktails;
    /** Where the stacks lie for the slots, one each; anew with every tick and whenever the bar's list changed past them. */
    private final ItemStack[] places = new ItemStack[PalmBarStation.MOST_INGREDIENTS];
    private List<ItemStack> written;
    private long swungAt = Long.MIN_VALUE;
    /** When a swing last counted, and how many have for the cocktail begun. */
    private long countedAt = Long.MIN_VALUE;
    private int swings;
    private long poursUntil = Long.MIN_VALUE;

    public PalmBarLogic(StationContext station) {
        bar = PalmBar.of(station.blockEntity());
        client = station.level().isClientSide();
        cocktails = PalmBarRecipes.all(station.level());
        station.state().bindSlots(PalmBarStation.INGREDIENTS, new SlotStorage() {
            @Override
            public int size() {
                return PalmBarStation.MOST_INGREDIENTS;
            }

            @Override
            public ItemStack get(int index) {
                return bar == null ? ItemStack.EMPTY : places()[index];
            }

            @Override
            public void set(int index, ItemStack stack) {
                if (bar == null) {
                    return;
                }
                places()[index] = stack;
                lay(List.of(places));
                written = List.copyOf(bar.ingredients());
            }
        });
        station.state().bindSlots(PalmBarStation.COCKTAIL, new SlotStorage() {
            @Override
            public int size() {
                return 1;
            }

            @Override
            public ItemStack get(int index) {
                return bar == null ? ItemStack.EMPTY : bar.cocktail();
            }

            @Override
            public void set(int index, ItemStack stack) {
                if (bar != null) {
                    bar.setCocktail(stack);
                }
            }
        });
        refresh(station);
    }

    /**
     * The slots' own view of the bar's list. The list closes up and changes its order with every write, and one action may write
     * several slots: they keep their places until it is over.
     */
    private ItemStack[] places() {
        List<ItemStack> lying = bar.ingredients();
        boolean known = written != null && written.size() == lying.size();
        for (int i = 0; known && i < lying.size(); i++) {
            known = written.get(i) == lying.get(i);
        }
        if (!known) {
            for (int i = 0; i < places.length; i++) {
                places[i] = i < lying.size() ? lying.get(i) : ItemStack.EMPTY;
            }
            written = List.copyOf(lying);
        }
        return places;
    }

    /** What lies on the counter from now on. A client only shows what the server says, in the server's order. */
    private void lay(List<ItemStack> stacks) {
        bar.setIngredients(client ? stacks : PalmBarRecipes.inOrder(cocktails, stacks));
    }

    @Override
    public void onOpen(StationContext station, Player player) {
        cocktails = PalmBarRecipes.all(station.level());
        refresh(station);
    }

    @Override
    public void tick(StationContext station) {
        written = null;
        refresh(station);
    }

    @Override
    public void onSlotChanged(StationContext station, SlotRef slot) {
        refresh(station);
    }

    /** Only what makes a cocktail with the rest goes onto the counter, and nothing while one is begun: as the bar has it. */
    @Override
    public boolean mayPlace(StationContext station, Player player, SlotRef slot, ItemStack stack) {
        if (bar == null || bar.isBegun() || !slot.group().equals(PalmBarStation.INGREDIENTS)) {
            return false;
        }
        List<ItemStack> others = new ArrayList<>(List.of(places()));
        others.remove(slot.index());
        return PalmBarRecipes.goesWith(cocktails, others, stack);
    }

    /** The ingredients of a cocktail begun are in the shaker: the bar gives none back until it is made. */
    @Override
    public boolean mayTake(StationContext station, Player player, SlotRef slot) {
        return bar != null && (!bar.isBegun() || !slot.group().equals(PalmBarStation.INGREDIENTS));
    }

    @Override
    public void onTaken(StationContext station, Player player, SlotRef slot, ItemStack stack) {
        if (slot.equals(PalmBarStation.COCKTAIL_SLOT)) {
            stack.onCraftedBy(station.level(), player, stack.getCount());
        }
    }

    @Override
    public void onCustomAction(StationContext station, Player player, String action, CompoundTag data) {
        if (bar == null || station.level().isClientSide()) {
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

    /**
     * One swing of the shaker; those that come too fast do not count. The bar's own fewer shakes are spread over them: the first swing
     * brings the first one, the last swing the last, which makes the cocktail.
     */
    private void swing(StationContext station, Player player) {
        Level level = station.level();
        long now = level.getGameTime();
        swungAt = now;
        ItemStack making = PalmBarRecipes.making(bar);
        if (now < poursUntil || making.isEmpty()
                || countedAt != Long.MIN_VALUE && now >= countedAt && now - countedAt < PalmBarStation.LEAST_SWING_TICKS) {
            return;
        }
        countedAt = now;
        swings = Math.min(PalmBarStation.SWINGS, swingsSoFar() + 1);
        if (bar.shakes() >= 1 + (swings - 1) * (PalmBar.SHAKES - 1) / (PalmBarStation.SWINGS - 1)) {
            return;
        }
        int had = bar.cocktail().getCount();
        for (ItemStack container : bar.shake(now)) {
            player.getInventory().placeItemBackInInventory(container);
        }
        if (bar.cocktail().getCount() > had) {
            swings = 0;
            poursUntil = now + PalmBarStation.POUR_TICKS;
            station.effect(PalmBarStation.EFFECT_MIXED, PalmBarStation.GLASS, about(making));
        }
    }

    /** How many swings the cocktail begun has had; for one shaken before without the station, as many as its shakes stand for. */
    private int swingsSoFar() {
        int shakes = bar.shakes();
        return shakes == 0 ? 0 : Math.max(swings, 1 + Mth.positiveCeilDiv((shakes - 1) * (PalmBarStation.SWINGS - 1), PalmBar.SHAKES - 1));
    }

    /** The cocktails that wait go to the cook: into the inventory, or at their feet when it is full. */
    private void take(StationContext station, Player player) {
        ItemStack taken = bar.cocktail().copy();
        if (taken.isEmpty()) {
            return;
        }
        bar.setCocktail(ItemStack.EMPTY);
        onTaken(station, player, PalmBarStation.COCKTAIL_SLOT, taken);
        station.effect(PalmBarStation.EFFECT_TAKEN, PalmBarStation.GLASS, about(taken));
        if (!player.getInventory().add(taken) && !taken.isEmpty()) {
            player.drop(taken, false);
        }
    }

    /** A pick in the book: its ingredients go into the shaker from the inventory, to what is there of the same cocktail. */
    private void fill(Player player, Dish recipe, int sets) {
        if (bar.isBegun()) {
            return;
        }
        // Laid out aside and written at once: the bar's list closes up and changes its order as single slots are written.
        SimpleContainer aside = new SimpleContainer(PalmBarStation.MOST_INGREDIENTS);
        for (int i = 0; i < bar.ingredients().size(); i++) {
            aside.setItem(i, bar.ingredients().get(i).copy());
        }
        SlotStorage slots = SlotStorage.of(aside, 0, PalmBarStation.MOST_INGREDIENTS);
        StationRecipes.Filled filled = StationRecipes.fill(player.getInventory(), recipe.ingredients(), StationRecipes.kinds(slots),
                PalmBarStation.MOST_INGREDIENTS, sets);
        if (filled != null) {
            StationRecipes.lay(slots, filled.kinds(), filled.parts());
            lay(new ArrayList<>(aside.getItems()));
        }
    }

    private static CompoundTag about(ItemStack stack) {
        CompoundTag data = new CompoundTag();
        data.putString(PalmBarStation.ITEM, BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        return data;
    }

    private void refresh(StationContext station) {
        CompoundTag own = station.state().data();
        ItemStack making = bar == null ? ItemStack.EMPTY : PalmBarRecipes.making(bar);
        own.putFloat(PalmBarStation.SHAKEN, making.isEmpty() ? 0.0F : Math.min(1.0F, swingsSoFar() / (float) PalmBarStation.SWINGS));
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
