package advRocketry.rocket;

import advRocketry.Main;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record ArrivalSeen(int ship) implements CustomPacketPayload {
    public static final Type<ArrivalSeen> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Main.MODID, "arrival_seen"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ArrivalSeen> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, ArrivalSeen::ship, ArrivalSeen::new);

    @Override
    public Type<ArrivalSeen> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, (payload, context) -> {
            if (context.player().getVehicle() instanceof RocketEntity rocket && rocket.getId() == payload.ship)
                rocket.arrivalWait.seen(context.player().getUUID());
        });
    }
}
