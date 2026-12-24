package com.pockyl.handson_letsdo.station;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.List;

/**
 * Beach Party's palm bar, as the station sees it: its own container and the numbers its menu shows ({@link BlockNumbers}). Nothing of
 * Beach Party is named here but the id of its block, so the bar stays Beach Party's in every way and the station only looks into it.
 *
 * <p>Slots, as the bar has them: the cocktail, then four ingredients. Numbers: ticks shaken, ticks a cocktail takes. It lets no hopper
 * in or out.
 */
public final class PalmBar {
    public static final String MOD_ID = "beachparty";
    public static final int COCKTAIL_SLOT = 0;
    public static final int FIRST_INGREDIENT = 1;
    public static final int INGREDIENTS = 4;
    public static final int SLOTS = 5;

    public static final int TIME = 0;
    public static final int TOTAL = 1;
    public static final int NUMBERS = 2;

    @SuppressWarnings("removal")
    public static final ResourceLocation BLOCK = new ResourceLocation(MOD_ID, "palm_bar");

    private final Container container;
    private final ContainerData numbers;
    private final HeldBar held;

    private PalmBar(Container container, ContainerData numbers, HeldBar held) {
        this.container = container;
        this.numbers = numbers;
        this.held = held;
    }

    /** The bar of {@code entity}, or null where there is none: a bar with other slots or numbers keeps its own menu. */
    public static PalmBar of(BlockEntity entity) {
        if (!(entity instanceof WorldlyContainer container) || container.getContainerSize() != SLOTS
                || !(entity instanceof HeldBar held)) {
            return null;
        }
        if (!BLOCK.equals(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(entity.getType()))) {
            return null;
        }
        ContainerData numbers = BlockNumbers.of(entity);
        if (numbers == null || numbers.getCount() != NUMBERS) {
            return null;
        }
        return new PalmBar(container, numbers, held);
    }

    /** {@link #of}, or an empty bar that holds nothing where there is none: what shows it never fails. */
    public static PalmBar orEmpty(BlockEntity entity) {
        PalmBar bar = entity == null ? null : of(entity);
        return bar != null ? bar : new PalmBar(new SimpleContainer(SLOTS), new SimpleContainerData(NUMBERS), null);
    }

    /** Whether this is a bar in the world, not the stand-in of {@link #orEmpty}. */
    public boolean isReal() {
        return held != null;
    }

    public Container container() {
        return container;
    }

    /** What the station adds to the bar; null for the stand-in. */
    public HeldBar held() {
        return held;
    }

    public ItemStack cocktail() {
        return container.getItem(COCKTAIL_SLOT);
    }

    /** What lies in the four ingredient slots, in their order, the empty ones too. */
    public List<ItemStack> ingredients() {
        List<ItemStack> stacks = new ArrayList<>(INGREDIENTS);
        for (int i = 0; i < INGREDIENTS; i++) {
            stacks.add(container.getItem(FIRST_INGREDIENT + i));
        }
        return stacks;
    }

    /** Ticks the cocktail has been shaken. */
    public int time() {
        return Math.max(0, numbers.get(TIME));
    }

    public void setTime(int ticks) {
        numbers.set(TIME, ticks);
    }

    /** Ticks a cocktail takes, set by the bar whenever an ingredient is laid in. */
    public int total() {
        return Math.max(1, numbers.get(TOTAL));
    }
}
