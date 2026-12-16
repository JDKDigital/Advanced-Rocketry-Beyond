// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.processing;

import advRocketry.Main;
import advRocketry.ModComponents;
import advRocketry.multiblock.Multiblocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** A projector selection changes only the held projector, after server validation. */
public record ProjectorSelection(Identifier machine, InteractionHand hand) implements CustomPacketPayload {
    public static final Type<ProjectorSelection> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Main.MODID, "projector_selection"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ProjectorSelection> CODEC = StreamCodec.of(
            (buffer, value) -> {
                buffer.writeIdentifier(value.machine());
                buffer.writeEnum(value.hand());
            },
            buffer -> new ProjectorSelection(buffer.readIdentifier(), buffer.readEnum(InteractionHand.class)));

    @Override
    public Type<ProjectorSelection> type() {
        return TYPE;
    }

    public boolean apply(Player player) {
        var stack = player.getItemInHand(hand);
        if (!(stack.getItem() instanceof HoloProjectorItem)
                || Multiblocks.get(player.level().registryAccess(), machine) == null) return false;
        stack.set(ModComponents.PROJECTOR_CHOICE, new ProjectorChoice(machine));
        return true;
    }

    public record Placement(Identifier machine, BlockPos anchor, Direction facing) implements CustomPacketPayload {
        public static final Type<Placement> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(Main.MODID, "projector_placement"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Placement> CODEC = StreamCodec.of(
                (buffer, value) -> {
                    buffer.writeIdentifier(value.machine());
                    buffer.writeBlockPos(value.anchor());
                    buffer.writeEnum(value.facing());
                },
                buffer -> new Placement(
                        buffer.readIdentifier(), buffer.readBlockPos(), buffer.readEnum(Direction.class)));

        @Override
        public Type<Placement> type() {
            return TYPE;
        }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1")
                .playToClient(
                        Placement.TYPE,
                        Placement.CODEC,
                        (payload, context) -> HoloProjectorItem.preview.select(
                                payload.machine(), payload.anchor(), payload.facing()));
        event.registrar("1").playToServer(TYPE, CODEC, (payload, context) -> payload.apply(context.player()));
    }
}
