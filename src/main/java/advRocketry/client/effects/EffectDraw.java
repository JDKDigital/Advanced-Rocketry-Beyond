package advRocketry.client.effects;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.lwjgl.system.MemoryStack;

public final class EffectDraw {
    private static final Vector4f WHITE = new Vector4f(1, 1, 1, 1);

    private final RenderPipeline pipeline;
    private final List<String> samplerNames = new ArrayList<>();
    private final List<GpuTextureView> samplerViews = new ArrayList<>();
    private final List<GpuSampler> samplers = new ArrayList<>();
    private final List<String> uniformNames = new ArrayList<>();
    private final List<GpuBuffer> uniforms = new ArrayList<>();
    private Matrix4fc modelView = new Matrix4f();
    private Vector4fc color = WHITE;

    private EffectDraw(RenderPipeline pipeline) {
        this.pipeline = pipeline;
    }

    public static EffectDraw with(RenderPipeline pipeline) {
        return new EffectDraw(pipeline);
    }

    public EffectDraw modelView(Matrix4fc matrix) {
        this.modelView = matrix;
        return this;
    }

    public EffectDraw color(float r, float g, float b, float a) {
        this.color = new Vector4f(r, g, b, a);
        return this;
    }

    public EffectDraw color(Vector4fc color) {
        this.color = color;
        return this;
    }

    public EffectDraw texture(String name, Identifier texture, boolean repeat) {
        var resource = Minecraft.getInstance().getTextureManager().getTexture(texture);
        GpuSampler sampler = repeat
                ? RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR)
                : RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        return texture(name, resource.getTextureView(), sampler);
    }

    public EffectDraw texture(String name, GpuTextureView view, GpuSampler sampler) {
        samplerNames.add(name);
        samplerViews.add(view);
        samplers.add(sampler);
        return this;
    }

    public EffectDraw uniform(String name, int size, Consumer<Std140Builder> writer) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            Std140Builder builder = Std140Builder.onStack(stack, size);
            writer.accept(builder);
            ByteBuffer data = builder.get();
            uniformNames.add(name);
            uniforms.add(RenderSystem.getDevice()
                    .createBuffer(
                            () -> "adv_rocketry " + pipeline.getLocation() + " / " + name,
                            GpuBuffer.USAGE_UNIFORM,
                            data));
        }
        return this;
    }

    public void draw(MeshData mesh) {
        try (mesh) {
            if (mesh.drawState().indexCount() == 0) return;
            var transforms =
                    RenderSystem.getDynamicUniforms().writeTransform(modelView, color, new Vector3f(), new Matrix4f());
            GpuBuffer vertices = pipeline.getVertexFormat().uploadImmediateVertexBuffer(mesh.vertexBuffer());
            GpuBuffer indices;
            VertexFormat.IndexType indexType;
            if (mesh.indexBuffer() == null) {
                var auto = RenderSystem.getSequentialBuffer(mesh.drawState().mode());
                indices = auto.getBuffer(mesh.drawState().indexCount());
                indexType = auto.type();
            } else {
                indices = pipeline.getVertexFormat().uploadImmediateIndexBuffer(mesh.indexBuffer());
                indexType = mesh.drawState().indexType();
            }
            RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
            GpuTextureView colorView = RenderSystem.outputColorTextureOverride != null
                    ? RenderSystem.outputColorTextureOverride
                    : ShaderCompatibility.worldView(target.getColorTextureView());
            GpuTextureView depthView = target.useDepth
                    ? (RenderSystem.outputDepthTextureOverride != null
                            ? RenderSystem.outputDepthTextureOverride
                            : target.getDepthTextureView())
                    : null;
            try (RenderPass pass = RenderSystem.getDevice()
                    .createCommandEncoder()
                    .createRenderPass(
                            () -> "adv_rocketry " + pipeline.getLocation(),
                            colorView,
                            OptionalInt.empty(),
                            depthView,
                            OptionalDouble.empty())) {
                pass.setPipeline(pipeline);
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("DynamicTransforms", transforms);
                for (int i = 0; i < uniforms.size(); i++) pass.setUniform(uniformNames.get(i), uniforms.get(i));
                for (int i = 0; i < samplers.size(); i++)
                    pass.bindTexture(samplerNames.get(i), samplerViews.get(i), samplers.get(i));
                pass.setVertexBuffer(0, vertices);
                pass.setIndexBuffer(indices, indexType);
                pass.drawIndexed(0, 0, mesh.drawState().indexCount(), 1);
            }
        } finally {
            for (GpuBuffer buffer : uniforms) buffer.close();
            uniforms.clear();
        }
    }

    public void drawBuffer(GpuBuffer vertices, int vertexCount) {
        try {
            int indexCount = vertexCount / 4 * 6;
            if (indexCount == 0) return;
            var transforms =
                    RenderSystem.getDynamicUniforms().writeTransform(modelView, color, new Vector3f(), new Matrix4f());
            var auto = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
            GpuBuffer indices = auto.getBuffer(indexCount);
            RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
            GpuTextureView colorView = RenderSystem.outputColorTextureOverride != null
                    ? RenderSystem.outputColorTextureOverride
                    : ShaderCompatibility.worldView(target.getColorTextureView());
            GpuTextureView depthView = target.useDepth
                    ? (RenderSystem.outputDepthTextureOverride != null
                            ? RenderSystem.outputDepthTextureOverride
                            : target.getDepthTextureView())
                    : null;
            try (RenderPass pass = RenderSystem.getDevice()
                    .createCommandEncoder()
                    .createRenderPass(
                            () -> "adv_rocketry " + pipeline.getLocation(),
                            colorView,
                            OptionalInt.empty(),
                            depthView,
                            OptionalDouble.empty())) {
                pass.setPipeline(pipeline);
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("DynamicTransforms", transforms);
                for (int i = 0; i < uniforms.size(); i++) pass.setUniform(uniformNames.get(i), uniforms.get(i));
                for (int i = 0; i < samplers.size(); i++)
                    pass.bindTexture(samplerNames.get(i), samplerViews.get(i), samplers.get(i));
                pass.setVertexBuffer(0, vertices);
                pass.setIndexBuffer(indices, auto.type());
                pass.drawIndexed(0, 0, indexCount, 1);
            }
        } finally {
            for (GpuBuffer buffer : uniforms) buffer.close();
            uniforms.clear();
        }
    }

    public void drawFullscreen() {
        try {
            RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
            try (RenderPass pass = RenderSystem.getDevice()
                    .createCommandEncoder()
                    .createRenderPass(
                            () -> "adv_rocketry " + pipeline.getLocation(),
                            target.getColorTextureView(),
                            OptionalInt.empty(),
                            target.useDepth ? target.getDepthTextureView() : null,
                            OptionalDouble.empty())) {
                pass.setPipeline(pipeline);
                RenderSystem.bindDefaultUniforms(pass);
                for (int i = 0; i < uniforms.size(); i++) pass.setUniform(uniformNames.get(i), uniforms.get(i));
                for (int i = 0; i < samplers.size(); i++)
                    pass.bindTexture(samplerNames.get(i), samplerViews.get(i), samplers.get(i));
                pass.draw(0, 3);
            }
        } finally {
            for (GpuBuffer buffer : uniforms) buffer.close();
            uniforms.clear();
        }
    }
}
