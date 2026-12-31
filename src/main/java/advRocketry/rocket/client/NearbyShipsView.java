package advRocketry.rocket.client;

import advRocketry.client.effects.EffectGeometry;
import advRocketry.client.effects.EffectProfiles;
import advRocketry.client.effects.ShaderCompatibility;
import advRocketry.rocket.NearbyShips;
import advRocketry.rocket.RocketAttitude;
import advRocketry.rocket.RocketEntity;
import advRocketry.rocket.RocketStructure;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;

public final class NearbyShipsView {
    private static final double DOT_RANGE = 80;
    private static final long STEP_MILLIS = NearbyShips.INTERVAL * 50L;
    private static final Map<Integer, Ship> SHIPS = new HashMap<>();
    private static final Map<Integer, Hull> HULLS = new HashMap<>();

    private NearbyShipsView() {}

    private record Hull(RocketStructure structure) {}

    private record Ship(NearbyShips.Seen from, NearbyShips.Seen to, long since) {
        float progress() {
            return Math.clamp((Util.getMillis() - since) / (float) STEP_MILLIS, 0, 1);
        }

        Vec3 offset() {
            return from.offset().lerp(to.offset(), progress());
        }

        Quaternionf attitude() {
            return new Quaternionf(from.attitude()).slerp(to.attitude(), progress());
        }

        NearbyShips.Seen now() {
            return new NearbyShips.Seen(to.ship(), offset(), attitude(), to.burning());
        }
    }

    public static void ships(NearbyShips.Payload payload) {
        Map<Integer, Ship> next = new HashMap<>();
        long now = Util.getMillis();
        for (NearbyShips.Seen seen : payload.ships()) {
            Ship before = SHIPS.get(seen.ship());
            next.put(seen.ship(), new Ship(before == null ? seen : before.now(), seen, now));
        }
        SHIPS.clear();
        SHIPS.putAll(next);
        HULLS.keySet().retainAll(next.keySet());
    }

    public static void hull(NearbyShips.Hull hull) {
        RocketStructure structure = RocketStructure.load(hull.blocks());
        HULLS.put(hull.ship(), new Hull(structure));
    }

    public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) clear();
    }

    private static void clear() {
        SHIPS.clear();
        HULLS.clear();
    }

    @Nullable
    public static Vec3 nearest() {
        return SHIPS.values().stream()
                .map(Ship::offset)
                .min(Comparator.comparingDouble(Vec3::lengthSqr))
                .orElse(null);
    }

    public static List<Vec3> distant() {
        List<Vec3> distant = new ArrayList<>();
        for (Map.Entry<Integer, Ship> entry : SHIPS.entrySet()) {
            Vec3 offset = entry.getValue().offset();
            if (!drawsHull(entry.getKey(), offset) || offset.length() > DOT_RANGE) distant.add(offset);
        }
        return distant;
    }

    private static boolean drawsHull(int ship, Vec3 offset) {
        return HULLS.containsKey(ship) && offset.length() < NearbyShips.HULL_RANGE;
    }

    private static int breadth(RocketStructure structure) {
        return Math.max(structure.width, structure.depth);
    }

    public static void render(SubmitCustomGeometryEvent event) {
        if (SHIPS.isEmpty() || ShaderCompatibility.shadowPass()) return;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null
                || !(client.player.getRootVehicle() instanceof RocketEntity rocket)
                || rocket.attitude(1) == null) return;
        float partialTick = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        var camera = event.getLevelRenderState().cameraRenderState;
        Vec3 origin = rocket.getPosition(partialTick).subtract(camera.pos);
        int light = client.getEntityRenderDispatcher().getPackedLightCoords(rocket, partialTick);
        var collector = event.getSubmitNodeCollector();
        var pose = event.getPoseStack();
        var profile = EffectProfiles.get("rocket");
        for (Map.Entry<Integer, Ship> entry : SHIPS.entrySet()) {
            Vec3 offset = entry.getValue().offset();
            if (!drawsHull(entry.getKey(), offset)) continue;
            Hull hull = HULLS.get(entry.getKey());
            if (offset.length() < (breadth(hull.structure()) + breadth(rocket.structure())) / 2d) continue;
            Vec3 place = origin.add(offset);
            double size = 2 * (breadth(hull.structure()) + hull.structure().height);
            if (!camera.cullFrustum.isVisible(AABB.ofSize(camera.pos.add(place), size, size, size))) continue;
            pose.pushPose();
            pose.translate(place.x, place.y, place.z);
            pose.mulPose(entry.getValue().attitude());
            pose.mulPose(Axis.XP.rotationDegrees(RocketAttitude.FLAT));
            pose.translate(-hull.structure().width / 2d, 0, -hull.structure().depth / 2d);
            RocketRenderer.drawHull(hull.structure(), null, pose, collector, light, 0);
            if (entry.getValue().to().burning()
                    && EffectGeometry.visible(camera.pos.add(place), profile)
                    && EffectGeometry.reserve())
                RocketExhaust.flames(
                        hull.structure(), EffectGeometry.time(rocket.level(), partialTick, profile), pose, collector);
            pose.popPose();
        }
    }
}
