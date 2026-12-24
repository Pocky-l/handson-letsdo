package com.pockyl.handson_letsdo.station;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.satisfy.beachparty.core.block.PalmBarBlock;
import net.satisfy.beachparty.core.block.entity.PalmBarBlockEntity;
import net.satisfy.beachparty.core.recipe.PalmBarRecipe;

import java.util.ArrayList;
import java.util.List;

/**
 * Beach Party's palm bar (1.21.1), as the station sees it: the ingredients on it (a list in the order they were put there, the first
 * one that of the recipe's first), the cocktail it has made and how often it has been shaken. The bar shakes, mixes and gives the
 * empty containers back by its own rules; the station only writes what lies there. Only loaded with Beach Party.
 */
public final class PalmBar {
    public static final int INGREDIENTS = PalmBarBlockEntity.MAX_INGREDIENTS;
    /** How many shakes a cocktail takes. */
    public static final int SHAKES = PalmBarBlockEntity.SHAKES;
    /** How many ticks after a shake the bar takes the next one. */
    public static final int SHAKE_TICKS = PalmBarBlockEntity.SHAKE_COOLDOWN;

    private final PalmBarBlockEntity bar;

    private PalmBar(PalmBarBlockEntity bar) {
        this.bar = bar;
    }

    /** The bar of a block entity, or null for anything else (a build of Beach Party whose bar this mod does not know). */
    public static PalmBar of(BlockEntity entity) {
        return entity instanceof PalmBarBlockEntity bar && entity instanceof BatchedBar ? new PalmBar(bar) : null;
    }

    /** What lies on the bar, the bar's own list. Written through {@link #setIngredients}. */
    public List<ItemStack> ingredients() {
        return bar.getIngredients();
    }

    /** What lies on the bar from now on; empty stacks are left out. Saved and sent to the clients. */
    public void setIngredients(List<ItemStack> stacks) {
        List<ItemStack> laid = new ArrayList<>(stacks);
        List<ItemStack> list = bar.getIngredients();
        list.clear();
        for (ItemStack stack : laid) {
            if (!stack.isEmpty() && list.size() < INGREDIENTS) {
                list.add(stack);
            }
        }
        ((BatchedBar) bar).handson$changed();
        showGlass();
    }

    /** The cocktails that wait. */
    public ItemStack cocktail() {
        return bar.getResult();
    }

    public void setCocktail(ItemStack cocktail) {
        ((BatchedBar) bar).handson$setResult(cocktail);
        ((BatchedBar) bar).handson$changed();
        showGlass();
    }

    /** Beach Party stands an unseen block for the glass over a bar that holds something: its own use and its hints go by it. */
    private void showGlass() {
        Level level = bar.getLevel();
        if (level != null && !level.isClientSide()) {
            PalmBarBlock.updateGlass(level, bar.getBlockPos(), bar);
        }
    }

    /** What the ingredients make by the bar's own look; empty for nothing yet. */
    public ItemStack matched() {
        PalmBarRecipe recipe = bar.getMatched();
        return recipe == null ? ItemStack.EMPTY : recipe.getResultItem();
    }

    /** How often the cocktail begun has been shaken. */
    public int shakes() {
        return bar.getShakes();
    }

    /** Whether a cocktail is begun: until it is made the bar gives nothing back and takes nothing more. */
    public boolean isBegun() {
        return bar.getShakes() > 0 && bar.getMatched() != null;
    }

    /** What a bar of an older world held as its menu went: Beach Party gives it back at the next use. */
    public boolean hasLeftovers() {
        return bar.hasLeftovers();
    }

    /**
     * The bar's own shake; it passes one that comes too soon after the last. The bar makes a cocktail only with none waiting, so the
     * ones that wait stand aside meanwhile. Returns the empty containers of what a finished cocktail used.
     */
    public List<ItemStack> shake(long time) {
        BatchedBar written = (BatchedBar) bar;
        ItemStack waiting = bar.getResult();
        written.handson$setResult(ItemStack.EMPTY);
        List<ItemStack> containers = bar.shake(time);
        if (!waiting.isEmpty()) {
            written.handson$setResult(waiting.copyWithCount(waiting.getCount() + bar.getResult().getCount()));
        }
        showGlass();
        return containers;
    }
}
