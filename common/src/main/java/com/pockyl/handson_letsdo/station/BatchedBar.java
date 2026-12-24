package com.pockyl.handson_letsdo.station;

import net.minecraft.world.item.ItemStack;

/**
 * What the station reaches in Beach Party's palm bar, added to it by {@code PalmBarMixin}. A bar without it is not one this mod knows
 * and keeps its own use.
 */
public interface BatchedBar {
    /** Puts {@code cocktail} where the bar keeps the one it has made. */
    void handson$setResult(ItemStack cocktail);

    /** After the bar's own list of ingredients was written: the bar looks for its recipe anew, is saved and tells the clients. */
    void handson$changed();
}
