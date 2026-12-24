package com.pockyl.handson_letsdo.client;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

import com.pockyl.diegesis.api.client.StationView;
import com.pockyl.handson_letsdo.Cookable;
import com.pockyl.handson_letsdo.station.Dish;
import com.pockyl.handson_letsdo.station.PalmBarRecipes;
import com.pockyl.handson_letsdo.station.PalmBarStation;
import com.pockyl.handson_letsdo.station.StationRecipes;

import java.util.ArrayList;
import java.util.List;

/**
 * The palm bar's book: every cocktail with its ingredients. A page picked lays one set of them out on the counter from the inventory,
 * with Shift as many as there are.
 */
final class PalmBarBook implements RecipeBook.Source {
    @Override
    public String memory() {
        return "palm_bar";
    }

    @Override
    public List<RecipeBook.Page> pages(StationView view) {
        List<RecipeBook.Page> pages = new ArrayList<>();
        for (Dish cocktail : PalmBarRecipes.all(view.level())) {
            if (Cookable.all(cocktail.ingredients())) {
                pages.add(new RecipeBook.Page(cocktail.id(), cocktail.result(), cocktail.ingredients(), List.of(), null, false));
            }
        }
        return pages;
    }

    @Override
    public void picked(StationView view, RecipeBook.Page page) {
        CompoundTag fill = new CompoundTag();
        fill.putString(PalmBarStation.RECIPE, page.key().toString());
        fill.putBoolean(PalmBarStation.ALL, Screen.hasShiftDown());
        view.sendAction(PalmBarStation.ACTION_FILL, fill);
    }

    @Override
    public List<ItemStack> inStation(StationView view) {
        return PalmBarBehavior.ingredientsOf(view).stream().filter(stack -> !stack.isEmpty()).toList();
    }

    /** The page of the cocktail that lies on the counter. */
    @Override
    public Object current(StationView view) {
        List<ItemStack> lying = PalmBarBehavior.ingredientsOf(view);
        for (Dish cocktail : PalmBarRecipes.all(view.level())) {
            if (!cocktail.ingredients().isEmpty() && StationRecipes.matches(cocktail.ingredients(), lying)) {
                return cocktail.id();
            }
        }
        return null;
    }
}
