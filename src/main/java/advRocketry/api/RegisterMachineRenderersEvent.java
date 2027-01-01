package advRocketry.api;

import advRocketry.processing.ProcessingBlock;
import advRocketry.processing.ProcessingBlockEntity;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;

/** Fired on the client to give machines of other mods a renderer, which only draws while the machine is formed. */
public final class RegisterMachineRenderersEvent extends Event implements IModBusEvent {
    private final Map<ProcessingBlock, BlockEntityRendererProvider<ProcessingBlockEntity, ?>> renderers =
            new HashMap<>();

    public <S extends BlockEntityRenderState> void register(
            ProcessingBlock machine, BlockEntityRendererProvider<ProcessingBlockEntity, S> renderer) {
        renderers.put(machine, renderer);
    }

    public Map<ProcessingBlock, BlockEntityRendererProvider<ProcessingBlockEntity, ?>> renderers() {
        return Map.copyOf(renderers);
    }
}
