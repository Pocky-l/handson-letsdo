package com.pockyl.handson_letsdo.station;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/** The palm bar's cocktails as the live recipe manager has them, read without naming a class of Beach Party. */
public final class PalmBarRecipes {
    public static final ResourceLocation TYPE = ResourceLocation.fromNamespaceAndPath(PalmBarStation.MOD_ID, "palm_bar_mixing");

    private PalmBarRecipes() {
    }

    @SuppressWarnings("unchecked")
    public static List<Dish> all(Level level) {
        RecipeType<Recipe<RecipeInput>> type = (RecipeType<Recipe<RecipeInput>>) BuiltInRegistries.RECIPE_TYPE.get(TYPE);
        if (type == null) {
            return List.of();
        }
        List<Dish> cocktails = new ArrayList<>();
        for (RecipeHolder<Recipe<RecipeInput>> recipe : level.getRecipeManager().getAllRecipesFor(type)) {
            ItemStack result = recipe.value().getResultItem(level.registryAccess());
            if (!result.isEmpty()) {
                cocktails.add(new Dish(recipe.id(), List.copyOf(recipe.value().getIngredients()), ItemStack.EMPTY, result.copy(), false));
            }
        }
        return cocktails;
    }

    /**
     * The cocktail the bar would shake of what lies on it, as it finds it itself; empty for none, and while another cocktail waits or
     * no more of them fit into one stack.
     */
    public static ItemStack making(PalmBar bar) {
        ItemStack made = bar.matched();
        ItemStack waiting = bar.cocktail();
        if (made.isEmpty() || waiting.isEmpty()) {
            return made;
        }
        return ItemStack.isSameItemSameComponents(waiting, made) && waiting.getCount() + made.getCount() <= waiting.getMaxStackSize() ? made
                : ItemStack.EMPTY;
    }

    /**
     * Whether {@code stack} goes with what lies on the bar: an ingredient of a cocktail that uses all of it, so a second
     * stack of what lies there already only for one that wants it twice.
     * Beach Party asks the same, but wants the cocktail's first ingredient first; {@link #inOrder} sees to that.
     */
    public static boolean goesWith(List<Dish> cocktails, List<ItemStack> lying, ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        List<ItemStack> with = new ArrayList<>();
        for (ItemStack there : lying) {
            if (!there.isEmpty()) {
                with.add(there);
            }
        }
        with.add(stack);
        return cocktails.stream().anyMatch(cocktail -> uses(cocktail.ingredients(), with));
    }

    /** {@code stacks} with the one in front that the bar wants there: it knows a cocktail only by its first ingredient. */
    public static List<ItemStack> inOrder(List<Dish> cocktails, List<ItemStack> stacks) {
        List<ItemStack> order = new ArrayList<>(stacks.stream().filter(stack -> !stack.isEmpty()).toList());
        for (int first = 0; first < order.size(); first++) {
            List<ItemStack> others = new ArrayList<>(order);
            ItemStack lead = others.remove(first);
            for (Dish cocktail : cocktails) {
                List<Ingredient> wanted = cocktail.ingredients();
                if (!wanted.isEmpty() && wanted.get(0).test(lead) && uses(wanted.subList(1, wanted.size()), others)) {
                    others.add(0, lead);
                    return others;
                }
            }
        }
        return order;
    }

    /** Whether every one of {@code stacks} is an ingredient of its own among {@code wanted}. */
    private static boolean uses(List<Ingredient> wanted, List<ItemStack> stacks) {
        if (stacks.isEmpty()) {
            return true;
        }
        for (int i = 0; i < wanted.size(); i++) {
            if (wanted.get(i).test(stacks.get(0))) {
                List<Ingredient> left = new ArrayList<>(wanted);
                left.remove(i);
                if (uses(left, stacks.subList(1, stacks.size()))) {
                    return true;
                }
            }
        }
        return false;
    }
}
