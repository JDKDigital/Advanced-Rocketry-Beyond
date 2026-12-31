package advRocketry.rocket.client;

import advRocketry.client.effects.EffectDraw;
import advRocketry.client.effects.EffectPipelines;
import advRocketry.rocket.ArrivalSeen;
import advRocketry.rocket.OrbitalMotion;
import advRocketry.rocket.RocketEntity;
import advRocketry.space.GalaxyData;
import advRocketry.space.GalaxySync;
import advRocketry.space.Planet;
import advRocketry.space.client.OrbitFrame;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.joml.Quaterniond;
import org.jspecify.annotations.Nullable;

public final class ArrivalView {
    private static final long HOLD_LIMIT = 500_000_000L;
    private static final long SEAT_LIMIT = 1_500_000_000L;
    private static final long FADE = 250_000_000L;
    private static final long LONGEST_STEP = 100_000_000L;
    private static final double JUMP = 128;
    private static final int SEAT_MEMORY = 20;
    private static final int STEADY_FRAMES = 2;
    private static final int GROUND_REACH = 24;
    private static final float LOOKING_DOWN = 35;

    private static @Nullable RenderTarget picture;
    private static @Nullable ClientLevel left;
    private static final long REPORT_LIMIT = 60_000_000_000L;
    private static @Nullable ClientLevel unreported;
    private static long unreportedSince;
    private static long lastFrame;
    private static long shownFor;
    private static long seatedAt;
    private static long fadingSince;
    private static int steady;
    private static int sinceSeated = SEAT_MEMORY;
    private static float yaw;
    private static float pitch;
    private static @Nullable Quaterniond turned;
    private static @Nullable Quaterniond upright;
    private static double cover;
    private static @Nullable ClientLevel seenLevel;
    private static @Nullable Vec3 seenAt;

    private ArrivalView() {}

    public static double cover() {
        return cover;
    }

    public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        drop();
        unreported = null;
        sinceSeated = SEAT_MEMORY;
    }

    public static void unload(LevelEvent.Unload event) {
        Minecraft client = Minecraft.getInstance();
        if (!aboard() || event.getLevel() != client.level) return;
        unreported = client.level;
        unreportedSince = System.nanoTime();
        begin(client, client.level);
    }

    public static void jump(RenderFrameEvent.Pre event) {
        Minecraft client = Minecraft.getInstance();
        Vec3 at = client.player != null && aboard() ? client.player.position() : null;
        if (at != null
                && seenAt != null
                && seenLevel == client.level
                && at.distanceToSqr(seenAt) > JUMP * JUMP
                && picture == null
                && client.screen == null) begin(client, null);
        seenLevel = client.level;
        seenAt = at;
    }

    private static void begin(Minecraft client, @Nullable ClientLevel from) {
        copy(client);
        left = from;
        lastFrame = System.nanoTime();
        shownFor = 0;
        seatedAt = 0;
        fadingSince = 0;
        steady = 0;
    }

    public static void frame(RenderFrameEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        RocketEntity rocket =
                client.player != null && client.player.getRootVehicle() instanceof RocketEntity ship ? ship : null;
        if (picture == null || seatedAt != 0) remember(client, rocket);
        if (unreported != null && System.nanoTime() - unreportedSince > REPORT_LIMIT) unreported = null;
        if (unreported != null
                && client.level != unreported
                && rocket != null
                && (picture == null || fadingSince != 0)) {
            unreported = null;
            ClientPacketDistributor.sendToServer(new ArrivalSeen(rocket.getId()));
        }
        if (picture == null) return;
        RenderTarget main = client.getMainRenderTarget();
        boolean otherScreen = client.screen != null && !(client.screen instanceof LevelLoadingScreen);
        if (client.level == null || otherScreen || picture.width != main.width || picture.height != main.height) {
            drop();
            return;
        }
        long now = System.nanoTime();
        shownFor += Math.min(now - lastFrame, LONGEST_STEP);
        lastFrame = now;
        if (seatedAt == 0 && rocket != null && client.level != left) {
            seatedAt = now;
            look(client, rocket);
        }
        if (fadingSince == 0) {
            boolean shown = seatedAt != 0 && client.screen == null;
            steady = shown && drawn(client) ? steady + 1 : 0;
            if (steady >= STEADY_FRAMES || shown && shownFor > HOLD_LIMIT || shownFor > SEAT_LIMIT)
                fadingSince = shownFor;
        }
        cover = fadingSince == 0 ? 1 : 1 - (shownFor - fadingSince) / (double) FADE;
        if (cover <= 0) drop();
        else draw((float) cover);
    }

    private static void remember(Minecraft client, @Nullable RocketEntity rocket) {
        if (rocket == null) return;
        yaw = client.player.getYRot();
        pitch = client.player.getXRot();
        var attitude = rocket.attitude(1);
        turned = attitude == null ? null : new Quaterniond(attitude);
        var frame = attitude == null || client.level == null ? null : OrbitFrame.of(rocket, client.level.getGameTime());
        upright = frame == null ? null : frame.upright();
    }

    private static void look(Minecraft client, RocketEntity rocket) {
        if (turned != null) {
            Planet planet = GalaxySync.clientPlanet(client.level.dimension().identifier());
            boolean ground = planet != null && planet.id != GalaxyData.SPACE_ID && upright != null;
            var view = OrbitalMotion.view(
                    ground ? new Quaterniond(upright).conjugate().mul(turned) : turned, yaw, pitch);
            yaw = (float) view.x;
            pitch = (float) view.y;
        } else if (rocket.navigation() != null && rocket.navigation().orbital()) yaw -= rocket.navigation().yaw;
        client.player.setYRot(yaw);
        client.player.yRotO = yaw;
        client.player.setYHeadRot(yaw);
        client.player.setXRot(pitch);
        client.player.xRotO = pitch;
    }

    private static boolean drawn(Minecraft client) {
        var center = client.player.chunkPosition();
        var under = client.level.getChunkSource().getChunkNow(center.x(), center.z());
        if (under == null) return false;
        if (under.getHighestFilledSectionIndex() < 0 || client.player.getXRot() < LOOKING_DOWN) return true;
        if (!gridInUse(client)) return surfaceDrawn(client);
        boolean visible = false;
        for (var section : client.levelRenderer.visibleSections) {
            double x = section.getRenderOrigin().getX() + 8 - client.player.getX();
            double z = section.getRenderOrigin().getZ() + 8 - client.player.getZ();
            if (x * x + z * z > GROUND_REACH * GROUND_REACH) continue;
            if (section.getSectionMesh() == CompiledSectionMesh.UNCOMPILED) return false;
            visible |= section.getSectionMesh().hasRenderableLayers();
        }
        return visible;
    }

    private static boolean surfaceDrawn(Minecraft client) {
        var center = client.player.chunkPosition();
        int reach = SectionPos.blockToSectionCoord(GROUND_REACH);
        boolean visible = false;
        for (int x = center.x() - reach; x <= center.x() + reach; x++) {
            for (int z = center.z() - reach; z <= center.z() + reach; z++) {
                var chunk = client.level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) return false;
                int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, 8, 8);
                if (top < client.level.getMinY()) continue;
                var surface = SectionPos.of(x, SectionPos.blockToSectionCoord(top), z);
                if (!client.gameRenderer
                        .getMainCamera()
                        .getCullFrustum()
                        .isVisible(new AABB(surface.origin()).expandTowards(15, 15, 15))) continue;
                if (!client.levelRenderer.isSectionCompiledAndVisible(surface.origin())) return false;
                visible = true;
            }
        }
        return visible;
    }

    private static void copy(Minecraft client) {
        RenderTarget main = client.getMainRenderTarget();
        if (picture == null || picture.width != main.width || picture.height != main.height) {
            drop();
            picture = new TextureTarget("adv_rocketry arrival", main.width, main.height, false);
        }
        RenderSystem.getDevice()
                .createCommandEncoder()
                .copyTextureToTexture(
                        main.getColorTexture(), picture.getColorTexture(), 0, 0, 0, 0, 0, main.width, main.height);
    }

    private static void drop() {
        if (picture != null) picture.destroyBuffers();
        picture = null;
        left = null;
        cover = 0;
    }

    private static void draw(float alpha) {
        EffectDraw.with(EffectPipelines.ARRIVAL)
                .texture(
                        "PictureSampler",
                        picture.getColorTextureView(),
                        RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST))
                .uniform("ArrivalData", 16, builder -> builder.putVec4(alpha, 0, 0, 0))
                .drawFullscreen();
    }

    static boolean aboard() {
        return sinceSeated < SEAT_MEMORY;
    }

    public static void tick(ClientTickEvent.Post event) {
        var player = Minecraft.getInstance().player;
        if (player != null && player.getRootVehicle() instanceof RocketEntity) sinceSeated = 0;
        else if (sinceSeated < SEAT_MEMORY) sinceSeated++;
    }

    private static boolean gridInUse(Minecraft client) {
        ViewArea area = client.levelRenderer.viewArea;
        return area != null
                && area.getClass() == ViewArea.class
                && area.getViewDistance() == client.options.getEffectiveRenderDistance();
    }
}
