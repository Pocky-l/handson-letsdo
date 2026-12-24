package com.pockyl.handson_letsdo.station;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/** The palm bar's cocktails as the live recipe manager has them, read without naming a class of Beach Party. */
public final class PalmBarRecipes {
    @SuppressWarnings("removal")
    public static final ResourceLocation TYPE = new ResourceLocation(PalmBar.MOD_ID, "palm_bar_mixing");

    private PalmBarRecipes() {
    }

    @SuppressWarnings("unchecked")
    private static RecipeType<Recipe<Container>> type() {
        return (RecipeType<Recipe<Container>>) BuiltInRegistries.RECIPE_TYPE.get(TYPE);
    }

    public static List<Dish> all(Level level) {
        RecipeType<Recipe<Container>> type = type();
        if (type == null) {
            return List.of();
        }
        List<Dish> cocktails = new ArrayList<>();
        for (Recipe<Container> recipe : level.getRecipeManager().getAllRecipesFor(type)) {
            ItemStack result = recipe.getResultItem(level.registryAccess());
            if (!result.isEmpty()) {
                cocktails.add(new Dish(recipe.getId(), List.copyOf(recipe.getIngredients()), ItemStack.EMPTY, result.copy(), false));
            }
        }
        return cocktails;
    }

    /**
     * The cocktail the bar would shake of what lies in it, found as its own tick finds it; empty for none, and while another
     * cocktail waits in its slot or that slot is full.
     */
    public static ItemStack making(Level level, PalmBar bar) {
        RecipeType<Recipe<Container>> type = type();
        if (type == null || bar.ingredients().stream().allMatch(ItemStack::isEmpty)) {
            return ItemStack.EMPTY;
        }
        ItemStack made = level.getRecipeManager().getRecipeFor(type, bar.container(), level)
                .map(recipe -> recipe.getResultItem(level.registryAccess()).copy()).orElse(ItemStack.EMPTY);
        ItemStack waiting = bar.cocktail();
        if (made.isEmpty() || waiting.isEmpty()) {
            return made;
        }
        return ItemStack.isSameItemSameTags(waiting, made) && waiting.getCount() + made.getCount() <= waiting.getMaxStackSize() ? made
                : ItemStack.EMPTY;
    }

    /** Whether some cocktail uses {@code stack}. */
    public static boolean uses(List<Dish> cocktails, ItemStack stack) {
        return !stack.isEmpty() && cocktails.stream()
                .anyMatch(cocktail -> cocktail.ingredients().stream().anyMatch(ingredient -> ingredient.test(stack)));
    }
}
