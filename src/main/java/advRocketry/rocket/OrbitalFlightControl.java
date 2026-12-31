package advRocketry.rocket;

import advRocketry.Main;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record OrbitalFlightControl(
        int ship, int sequence, OrbitalMotion.Input input, boolean toggleRcs, boolean toggleAssist, boolean toggleOrbit)
        implements CustomPacketPayload {
    static final int MAX_PER_TICK = 20;
    public static final Type<OrbitalFlightControl> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Main.MODID, "orbital_flight_control"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OrbitalFlightControl> CODEC = StreamCodec.of(
            (buffer, value) -> {
                buffer.writeVarInt(value.ship);
                buffer.writeVarInt(value.sequence);
                buffer.writeByte(value.input.thrust());
                buffer.writeByte(value.input.strafe());
                buffer.writeByte(value.input.vertical());
                buffer.writeByte(value.input.pitch());
                buffer.writeByte(value.input.yaw());
                buffer.writeByte(value.input.roll());
                buffer.writeBoolean(value.input.brake());
                buffer.writeBoolean(value.toggleRcs);
                buffer.writeBoolean(value.toggleAssist);
                buffer.writeBoolean(value.toggleOrbit);
            },
            buffer -> new OrbitalFlightControl(
                    buffer.readVarInt(),
                    buffer.readVarInt(),
                    new OrbitalMotion.Input(
                            buffer.readByte(),
                            buffer.readByte(),
                            buffer.readByte(),
                            buffer.readByte(),
                            buffer.readByte(),
                            buffer.readByte(),
                            buffer.readBoolean()),
                    buffer.readBoolean(),
                    buffer.readBoolean(),
                    buffer.readBoolean()));

    @Override
    public Type<OrbitalFlightControl> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("3").playToServer(TYPE, CODEC, (payload, context) -> {
            if (context.player().getVehicle() instanceof RocketEntity rocket)
                rocket.orbitalControls(context.player(), payload);
        });
    }
}
