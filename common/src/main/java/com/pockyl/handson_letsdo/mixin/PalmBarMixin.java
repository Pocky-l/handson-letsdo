package com.pockyl.handson_letsdo.mixin;

import net.minecraft.world.item.ItemStack;
import net.satisfy.beachparty.core.block.entity.PalmBarBlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.pockyl.handson_letsdo.station.BatchedBar;

import java.util.List;

/**
 * The station lays stacks on Beach Party's palm bar; the bar's own use puts one of each there and its last shake clears them all away.
 * However it is shaken, at the station or by the bar's own use, one of each is mixed now and the rest stays for the next cocktail.
 * With one of each the bar is as Beach Party made it.
 */
@Mixin(PalmBarBlockEntity.class)
public abstract class PalmBarMixin implements BatchedBar {
    @Shadow(remap = false)
    @Final
    private List<ItemStack> ingredients;

    @Shadow(remap = false)
    private ItemStack result;

    /** What a cocktail finished by this shake leaves lying. */
    @Unique
    private List<ItemStack> handson$rest = List.of();

    @Shadow(remap = false)
    private void markIngredientsChanged() {
    }

    @Override
    public void handson$setResult(ItemStack cocktail) {
        result = cocktail;
    }

    @Override
    public void handson$changed() {
        markIngredientsChanged();
    }

    @Inject(method = "shake", at = @At("HEAD"), remap = false)
    private void handson$countTheRest(long time, CallbackInfoReturnable<List<ItemStack>> callback) {
        handson$rest = ingredients.stream().filter(stack -> stack.getCount() > 1).map(stack -> stack.copyWithCount(stack.getCount() - 1)).toList();
    }

    @Inject(method = "shake", at = @At("RETURN"), remap = false)
    private void handson$keepTheRest(long time, CallbackInfoReturnable<List<ItemStack>> callback) {
        if (!handson$rest.isEmpty() && ingredients.isEmpty()) {
            ingredients.addAll(handson$rest);
            markIngredientsChanged();
        }
        handson$rest = List.of();
    }
}
