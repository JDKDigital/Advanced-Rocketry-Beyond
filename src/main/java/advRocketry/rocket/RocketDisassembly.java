package advRocketry.rocket;

import advRocketry.util.HandlerBridge;
import advRocketry.util.TagIo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

final class RocketDisassembly {
    private RocketDisassembly() {}

    static void disassemble(RocketEntity rocket, @Nullable Player player) {
        if (rocket.isRemoved()
                || !(rocket.level() instanceof ServerLevel level)
                || rocket.flight() != 0
                || player != null && !player.mayBuild()
                || !rocket.getPassengers().isEmpty()) return;
        if (TransferSaves.retrying(rocket)) {
            refuseDisassembly(
                    player, Component.translatable("message.adv_rocketry.rocket.the_rocket_is_still_being_saved"));
            return;
        }
        BlockPos origin = rocket.origin();
        for (var cell : rocket.structure.cells) {
            BlockPos position = origin.offset(cell.position());
            if (!level.isInWorldBounds(position)
                    || !level.getWorldBorder().isWithinBounds(position)
                    || !level.getBlockState(position).canBeReplaced()) {
                refuseDisassembly(
                        player,
                        Component.translatable("message.adv_rocketry.rocket.the_rocket_needs_clear_space_before"));
                return;
            }
        }
        int primary = Math.max(0, (int) Math.floor(rocket.propellant - rocket.primaryFuelCarry + 1e-9));
        long capacity = 0;
        for (var cell : rocket.structure.cells)
            if (cell.state().getBlock() instanceof RocketPartBlock part && part.kind == RocketPartBlock.Kind.TANK)
                capacity += part.tank().scaledCapacity();
        if (capacity < primary) {
            refuseDisassembly(
                    player, Component.translatable("message.adv_rocketry.rocket.the_rocket_tanks_cannot_hold_its"));
            return;
        }
        Entity placer = player == null ? rocket : player;
        for (var cell : rocket.structure.cells) {
            BlockPos position = origin.offset(cell.position());
            if (player != null && !level.mayInteract(player, position)
                    || NeoForge.EVENT_BUS
                            .post(
                                    new BlockEvent.EntityPlaceEvent(
                                            BlockSnapshot.create(level.dimension(), level, position),
                                            level.getBlockState(position.below()),
                                            placer) {
                                        // Preflight runs before placement; listeners still need the proposed block.
                                        @Override
                                        public BlockState getState() {
                                            return cell.state();
                                        }

                                        @Override
                                        public BlockState getPlacedBlock() {
                                            return cell.state();
                                        }
                                    })
                            .isCanceled()) {
                refuseDisassembly(
                        player,
                        Component.translatable("message.adv_rocketry.rocket.the_rocket_cannot_be_disassembled_here"));
                return;
            }
        }
        for (var cell : rocket.structure.cells) {
            BlockPos position = origin.offset(cell.position());
            level.setBlock(position, cell.state(), 2);
            TransferSaves.blocksPlaced(level, position);
            var entity = level.getBlockEntity(position);
            if (entity != null) {
                TagIo.load(entity, cell.data(), rocket.registryAccess());
                if (entity instanceof RocketBlockEntity component
                        && cell.state().getBlock() instanceof RocketPartBlock part
                        && part.kind == RocketPartBlock.Kind.TANK) {
                    int amount = Math.min(part.tank().scaledCapacity(), primary);
                    if (component.energyCell()) component.energy.setEnergy(amount);
                    else
                        component.tank.setFluid(
                                new FluidStack(BuiltInRegistries.FLUID.getValue(rocket.primaryFluid), amount));
                    primary -= amount;
                }
                entity.setChanged();
            }
        }
        for (ItemStack cargo : rocket.missionCargo) {
            ItemStack remaining = cargo.copy();
            for (var cell : rocket.structure.cells) {
                BlockPos position = origin.offset(cell.position());
                var handler = HandlerBridge.itemAt(level, position, null);
                if (handler == null) continue;
                for (int slot = 0; slot < handler.getSlots() && !remaining.isEmpty(); slot++)
                    remaining = handler.insertItem(slot, remaining, false);
                if (remaining.isEmpty()) break;
            }
            if (!remaining.isEmpty()) Block.popResource(level, origin, remaining);
        }
        TransferSaves.blocksPlaced(level, rocket.blockPosition());
        TransferSaves.blocksPlaced(level, origin);
        for (BlockPos earlier : rocket.asteroidPath)
            if (level.isLoaded(earlier)) TransferSaves.blocksPlaced(level, earlier);
        if (player instanceof ServerPlayer builder) TransferSaves.inventoryChanged(builder);
        rocket.discard();
    }

    static void refuseDisassembly(@Nullable Player player, Component message) {
        if (player != null) player.sendOverlayMessage(message);
    }
}
