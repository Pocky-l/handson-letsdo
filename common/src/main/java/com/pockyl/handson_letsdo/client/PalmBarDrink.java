package com.pockyl.handson_letsdo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.satisfy.beachparty.client.renderer.block.CocktailRenderer;
import net.satisfy.beachparty.core.block.entity.CocktailBlockEntity;

import com.pockyl.diegesis.api.client.NodePainter;

/**
 * The drink in a cocktail's glass: Beach Party's (1.21.1) block models are the empty glass with its garnish, and its own renderer
 * fills it. Drawn by that renderer at the node that shows the glass. Only loaded with Beach Party.
 */
final class PalmBarDrink implements NodePainter {
    private BlockState glass;

    /** The glass to fill: the state its node shows; null for none. */
    void show(BlockState glass) {
        this.glass = glass;
    }

    @Override
    public void paint(PoseStack poseStack, MultiBufferSource buffers, int light) {
        if (glass == null || !(Minecraft.getInstance().getBlockEntityRenderDispatcher()
                .getRenderer(new CocktailBlockEntity(BlockPos.ZERO, glass)) instanceof CocktailRenderer renderer)) {
            return;
        }
        poseStack.pushPose();
        poseStack.scale(16.0F, 16.0F, 16.0F);
        poseStack.translate(-0.5F, 0.0F, -0.5F);
        renderer.renderFull(glass, poseStack, buffers, 0.0F, 0.0F, light, OverlayTexture.NO_OVERLAY);
        poseStack.popPose();
    }
}
