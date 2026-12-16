package advRocketry.transport;

import advRocketry.Main;
import advRocketry.util.HandlerBridge;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.items.ItemStackHandler;

@EventBusSubscriber(modid = Main.MODID)
public final class ChangingEnergySink extends EnergyStorage {
    public static final Map<BlockPos, ChangingEnergySink> SINKS = new HashMap<>();
    public static final Map<BlockPos, ItemStackHandler> ITEMS = new HashMap<>();
    public boolean accepting;

    public ChangingEnergySink() {
        super(100000);
    }

    @Override
    public int receiveEnergy(int amount, boolean simulate) {
        return simulate || accepting ? super.receiveEnergy(amount, simulate) : 0;
    }

    @SubscribeEvent
    public static void register(RegisterCapabilitiesEvent event) {
        event.registerBlock(
                Capabilities.Item.BLOCK,
                (level, pos, state, entity, side) -> ITEMS.containsKey(pos) ? HandlerBridge.item(ITEMS.get(pos)) : null,
                Blocks.DIAMOND_BLOCK);
        event.registerBlock(
                Capabilities.Energy.BLOCK,
                (level, pos, state, entity, side) ->
                        SINKS.containsKey(pos) ? HandlerBridge.energy(SINKS.get(pos)) : null,
                Blocks.EMERALD_BLOCK);
    }
}
