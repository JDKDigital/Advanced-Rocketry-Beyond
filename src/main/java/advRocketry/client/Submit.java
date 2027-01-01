package advRocketry.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.function.BiConsumer;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;

public final class Submit {
    private Submit() {}

    public static void draw(
            OrderedSubmitNodeCollector collector,
            PoseStack pose,
            RenderType type,
            BiConsumer<PoseStack, VertexConsumer> body) {
        collector.submitCustomGeometry(pose, type, (last, vertices) -> {
            PoseStack local = new PoseStack();
            local.last().set(last);
            body.accept(local, vertices);
        });
    }
}
