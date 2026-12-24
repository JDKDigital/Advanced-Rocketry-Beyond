package advRocketry.testing;

import advRocketry.Main;
import advRocketry.rocket.RocketPartBlock;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.gametest.GameTestHooks;
import net.neoforged.neoforge.registries.RegisterEvent;

@EventBusSubscriber(modid = Main.MODID)
public final class TestRocketParts {
    public static final Identifier SCRAP_MOTOR = id("scrap_motor");
    public static final Identifier BARE_MOTOR = id("bare_motor");
    public static final Identifier SCRAP_TANK = id("scrap_tank");
    public static final Identifier MOON_GUIDANCE = id("moon_guidance");
    public static final Identifier INNER_GUIDANCE = id("inner_guidance");
    public static final Identifier OUTER_GUIDANCE = id("outer_guidance");
    public static final Identifier LIMITED_BUILDER = id("limited_builder");
    private static final Map<Identifier, RocketPartBlock.Kind> KINDS = Map.of(
            LIMITED_BUILDER, RocketPartBlock.Kind.BUILDER,
            SCRAP_MOTOR, RocketPartBlock.Kind.ENGINE,
            BARE_MOTOR, RocketPartBlock.Kind.ENGINE,
            SCRAP_TANK, RocketPartBlock.Kind.TANK,
            MOON_GUIDANCE, RocketPartBlock.Kind.GUIDANCE,
            INNER_GUIDANCE, RocketPartBlock.Kind.GUIDANCE,
            OUTER_GUIDANCE, RocketPartBlock.Kind.GUIDANCE);

    private TestRocketParts() {}

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("rocket_part_test", path);
    }

    private static BlockBehaviour.Properties properties(Identifier id) {
        return BlockBehaviour.Properties.of().setId(ResourceKey.create(Registries.BLOCK, id));
    }

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        if (!GameTestHooks.isGametestEnabled()) return;
        KINDS.forEach(
                (id, kind) -> event.register(Registries.BLOCK, id, () -> new RocketPartBlock(kind, properties(id))));
    }

    public static RocketPartBlock block(Identifier id) {
        if (BuiltInRegistries.BLOCK.getValue(id) instanceof RocketPartBlock part) return part;
        throw new IllegalStateException("Test rocket part " + id + " is not registered");
    }
}
