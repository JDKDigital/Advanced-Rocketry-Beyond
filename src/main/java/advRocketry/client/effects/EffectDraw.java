package advRocketry.client.effects;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;

public final class EffectDraw {
    private static final Vector4f WHITE = new Vector4f(1, 1, 1, 1);
    private static final ByteBufferBuilder SHARED = new ByteBufferBuilder(786432);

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

    public static BufferBuilder begin(VertexFormat format) {
        return new BufferBuilder(SHARED, PrimitiveTopology.QUADS, format);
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
            try (RenderPass pass = mainPass()) {
                draw(mesh, pass);
            }
        } finally {
            releaseUniforms();
        }
    }

    public void drawBuffer(GpuBuffer vertices, int vertexCount) {
        try {
            int indexCount = vertexCount / 4 * 6;
            if (indexCount == 0) return;
            var auto = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
            GpuBuffer indices = auto.getBuffer(indexCount);
            try (RenderPass pass = mainPass()) {
                bind(pass, transforms());
                pass.setVertexBuffer(0, vertices.slice());
                pass.setIndexBuffer(indices, auto.type());
                pass.drawIndexed(indexCount, 1, 0, 0, 0);
            }
        } finally {
            releaseUniforms();
        }
    }

    public void drawFullscreen() {
        try {
            RenderTarget target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
            try (RenderPass pass = RenderSystem.getDevice()
                    .createCommandEncoder()
                    .createRenderPass(
                            () -> "adv_rocketry " + pipeline.getLocation(),
                            target.getColorTextureView(),
                            Optional.empty(),
                            null,
                            OptionalDouble.empty())) {
                bind(pass, null);
                pass.draw(3, 1, 0, 0);
            }
        } finally {
            releaseUniforms();
        }
    }

    private void draw(MeshData mesh, RenderPass pass) {
        bind(pass, transforms());
        submit(mesh, pass);
    }

    private static void submit(MeshData mesh, RenderPass pass) {
        var device = RenderSystem.getDevice();
        GpuBuffer vertices =
                device.createBuffer(() -> "adv_rocketry vertices", GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer());
        GpuBuffer ownedIndices = null;
        try {
            GpuBuffer indices;
            IndexType indexType;
            ByteBuffer indexData = mesh.indexBuffer();
            if (indexData == null) {
                var auto = RenderSystem.getSequentialBuffer(mesh.drawState().primitiveTopology());
                indices = auto.getBuffer(mesh.drawState().indexCount());
                indexType = auto.type();
            } else {
                ownedIndices = device.createBuffer(() -> "adv_rocketry indices", GpuBuffer.USAGE_INDEX, indexData);
                indices = ownedIndices;
                indexType = mesh.drawState().indexType();
            }
            pass.setVertexBuffer(0, vertices.slice());
            pass.setIndexBuffer(indices, indexType);
            pass.drawIndexed(mesh.drawState().indexCount(), 1, 0, 0, 0);
        } finally {
            vertices.close();
            if (ownedIndices != null) ownedIndices.close();
        }
    }

    private GpuBufferSlice transforms() {
        return RenderSystem.getDynamicUniforms()
                .writeTransform(new Matrix4f(modelView), new Vector4f(color), new Vector3f(), new Matrix4f());
    }

    private void bind(RenderPass pass, @Nullable GpuBufferSlice transforms) {
        pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
        RenderSystem.bindDefaultUniforms(pass);
        if (transforms != null) pass.setUniform("DynamicTransforms", transforms);
        for (int i = 0; i < uniforms.size(); i++) pass.setUniform(uniformNames.get(i), uniforms.get(i));
        for (int i = 0; i < samplers.size(); i++)
            pass.setUniform(samplerNames.get(i), samplerViews.get(i), samplers.get(i));
    }

    private RenderPass mainPass() {
        RenderTarget target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        return RenderSystem.getDevice()
                .createCommandEncoder()
                .createRenderPass(
                        () -> "adv_rocketry " + pipeline.getLocation(),
                        target.getColorTextureView(),
                        Optional.empty(),
                        target.hasDepth() ? target.getDepthTextureView() : null,
                        OptionalDouble.empty());
    }

    private void releaseUniforms() {
        for (GpuBuffer buffer : uniforms) buffer.close();
        uniforms.clear();
    }
}
