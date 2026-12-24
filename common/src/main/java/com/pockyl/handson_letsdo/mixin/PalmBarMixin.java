package com.pockyl.handson_letsdo.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.satisfy.beachparty.core.block.entity.PalmBarBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.handson_letsdo.station.HeldBar;
import com.pockyl.handson_letsdo.station.PalmBarStation;

/**
 * Beach Party's palm bar waits for the shaker while a cook is at its station: its own tick, which would shake by itself, is held back
 * until the cook has shaken ({@link HeldBar}). And it tells the clients near it what it holds whenever that changes (Beach Party tells
 * them nothing), so that the counter looks the same in the world as at the station. Its mixing and its menu stay as they are.
 */
@Pseudo
@Mixin(PalmBarBlockEntity.class)
public abstract class PalmBarMixin implements HeldBar {
    /** In what the clients are sent only, never saved: the server that sent it has this mod. */
    @Unique
    private static final String HANDSON_TOLD = "HandsOnTold";

    @Shadow(remap = false)
    private NonNullList<ItemStack> inventory;

    @Unique
    private long handson$waits = Long.MIN_VALUE;
    @Unique
    private boolean handson$once;
    /** What the clients were last told, to tell them again only when it changed; 0 before the first look. */
    @Unique
    private int handson$shown;
    @Unique
    private boolean handson$told;

    @Override
    public void handson$waitUntil(long gameTime) {
        handson$waits = gameTime;
    }

    @Override
    public void handson$tickOnce() {
        PalmBarBlockEntity self = (PalmBarBlockEntity) (Object) this;
        BlockEntity entity = (BlockEntity) (Object) this;
        handson$once = true;
        try {
            PalmBarBlockEntity.tick(entity.getLevel(), entity.getBlockPos(), entity.getBlockState(), self);
        } finally {
            handson$once = false;
        }
    }

    @Override
    public boolean handson$told() {
        return handson$told;
    }

    /** The bar counts nothing a client would count on by itself. */
    @Override
    public long handson$toldAt(long now) {
        return now;
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void handson$waitForTheShaker(Level level, BlockPos pos, BlockState state, PalmBarBlockEntity bar, CallbackInfo ci) {
        if (level.isClientSide()) {
            return;
        }
        PalmBarMixin self = (PalmBarMixin) (Object) bar;
        self.handson$tell(level, pos, state);
        long left = self.handson$waits - level.getGameTime();
        if (!self.handson$once && left >= 0L && left <= 1L) {
            ci.cancel();
        }
    }

    @Unique
    private void handson$tell(Level level, BlockPos pos, BlockState state) {
        if (!PalmBarStation.isRegistered()) {
            return;
        }
        int seen = 1;
        for (ItemStack stack : inventory) {
            Tag tag = stack.getTag();
            seen = seen * 31 + (stack.isEmpty() ? 0 : (stack.getItem().hashCode() * 31 + stack.getCount()) * 31 + (tag == null ? 0 : tag.hashCode()));
        }
        seen = seen == 0 ? 1 : seen;
        if (seen != handson$shown) {
            handson$shown = seen;
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Inject(method = "load", at = @At("TAIL"), require = 0)
    private void handson$load(CompoundTag tag, CallbackInfo ci) {
        if (tag.getBoolean(HANDSON_TOLD)) {
            handson$told = true;
        }
    }

    @Override
    public CompoundTag handson$updateTag() {
        CompoundTag tag = ((BlockEntity) (Object) this).saveWithoutMetadata();
        tag.putBoolean(HANDSON_TOLD, true);
        return tag;
    }
}
