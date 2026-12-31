package advRocketry.life;

import advRocketry.Main;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record SuitPaint(int container, boolean worn, SuitColors colors) implements CustomPacketPayload {
    public static final Type<SuitPaint> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Main.MODID, "suit_paint"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SuitPaint> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT,
            SuitPaint::container,
            ByteBufCodecs.BOOL,
            SuitPaint::worn,
            SuitColors.STREAM_CODEC,
            SuitPaint::colors,
            SuitPaint::new);

    @Override
    public Type<SuitPaint> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, (payload, context) -> {
            var player = context.player();
            if (player.containerMenu instanceof SuitWorkstationMenu menu
                    && menu.containerId == payload.container()
                    && menu.stillValid(player)) menu.paint(player, payload.worn(), payload.colors());
        });
    }
}
