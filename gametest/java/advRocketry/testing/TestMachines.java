package advRocketry.testing;

import advRocketry.Main;
import advRocketry.processing.ProcessingBlock;
import advRocketry.processing.ProcessingRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.gametest.GameTestHooks;
import net.neoforged.neoforge.registries.RegisterEvent;

@EventBusSubscriber(modid = Main.MODID)
public final class TestMachines {
    public static final Identifier STAR_FORGE = Identifier.fromNamespaceAndPath("machine_type_test", "star_forge");

    private TestMachines() {}

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        if (!GameTestHooks.isGametestEnabled()) return;
        event.register(
                Registries.BLOCK,
                STAR_FORGE,
                () -> new ProcessingBlock(null, false, ProcessingRegistry.blockProps(STAR_FORGE)));
    }
}
