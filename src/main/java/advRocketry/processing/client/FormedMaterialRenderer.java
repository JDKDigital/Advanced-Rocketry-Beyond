package advRocketry.processing.client;

import advRocketry.Main;
import advRocketry.multiblock.PlacedMultiblock;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class FormedMaterialRenderer {
    private static final Identifier MODEL =
            Identifier.fromNamespaceAndPath(Main.MODID, "multiblock/formed_machine_trim.obj");
    private static final Identifier TEXTURE =
            Identifier.fromNamespaceAndPath(Main.MODID, "textures/machine/formed_machine_trim.png");

    private static ObjModel model;

    private FormedMaterialRenderer() {}

    public record Trim(BlockPos offset, String part, float yOffset, float yScale, int light) {}

    public static void clearModel() {
        model = null;
    }

    public static FormedDeckRenderer.Plan slabs(PlacedMultiblock layout) {
        return layout == null ? null : FormedDeckRenderer.plan(layout);
    }

    public static void submitSlabs(FormedDeckRenderer.Plan plan, SubmitNodeCollector collector, PoseStack pose) {
        FormedDeckRenderer.submit(plan, collector, pose);
    }

    public static Trim trim(BlockEntity entity, BlockPos pos, String part, float yOffset, float yScale) {
        return new Trim(
                pos.subtract(entity.getBlockPos()),
                part,
                yOffset,
                yScale,
                LevelRenderer.getLightCoords(entity.getLevel(), pos.above()));
    }

    public static void submit(Trim trim, SubmitNodeCollector collector, PoseStack pose) {
        if (trim == null) return;
        if (model == null) model = new ObjModel(MODEL);
        pose.pushPose();
        pose.translate(
                trim.offset().getX(),
                trim.offset().getY() + trim.yOffset(),
                trim.offset().getZ());
        pose.scale(1, trim.yScale(), 1);
        model.submitPart(
                collector,
                RenderTypes.entityCutout(TEXTURE),
                pose,
                trim.part(),
                trim.light(),
                OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
}
