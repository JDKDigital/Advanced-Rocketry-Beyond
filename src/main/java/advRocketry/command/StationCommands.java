package advRocketry.command;

import advRocketry.orbit.Station;
import advRocketry.orbit.StationRecovery;
import advRocketry.space.GalaxyData;
import advRocketry.space.Planet;
import advRocketry.util.Texts;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.util.Map;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.util.Prediction;

final class StationCommands {
    private static final SuggestionProvider<CommandSourceStack> STATIONS =
            (context, builder) -> SharedSuggestionProvider.suggest(
                    GalaxyData.get(context.getSource().getServer()).stations.entrySet().stream()
                            .filter(entry -> entry.getValue().free())
                            .map(entry -> Long.toString(entry.getKey())),
                    builder);

    private StationCommands() {}

    static LiteralArgumentBuilder<CommandSourceStack> create() {
        return Commands.literal("station")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("list").executes(context -> list(context.getSource())))
                .then(Commands.literal("chip")
                        .then(Commands.argument("station", LongArgumentType.longArg(1))
                                .suggests(STATIONS)
                                .executes(context -> give(
                                        context.getSource(),
                                        LongArgumentType.getLong(context, "station"),
                                        context.getSource().getPlayerOrException()))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(context -> give(
                                                context.getSource(),
                                                LongArgumentType.getLong(context, "station"),
                                                EntityArgument.getPlayer(context, "player"))))));
    }

    private static int list(CommandSourceStack source) {
        GalaxyData galaxy = GalaxyData.get(source.getServer());
        if (galaxy.stations.isEmpty()) {
            source.sendSuccess(() -> Component.translatable("message.adv_rocketry.station_command.none"), false);
            return 0;
        }
        galaxy.stations.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(entry -> source.sendSuccess(
                        () -> Texts.translate(
                                "message.adv_rocketry.station_command.entry",
                                entry.getKey(),
                                location(galaxy, entry.getValue()),
                                owner(source.getServer(), entry.getValue())),
                        false));
        return galaxy.stations.size();
    }

    private static Component location(GalaxyData galaxy, Station station) {
        if (station.attachedTo != null)
            return Texts.translate("message.adv_rocketry.station_command.docked", station.attachedTo);
        if (!station.deployed) return Component.translatable("message.adv_rocketry.station_command.packed");
        Planet planet = galaxy.planets.get(station.orbitPlanet);
        return Texts.translate(
                "message.adv_rocketry.station_command.orbiting",
                planet == null ? Integer.toString(station.orbitPlanet) : planet.name,
                station.x,
                station.y,
                station.z);
    }

    private static Component owner(MinecraftServer server, Station station) {
        if (station.owner == null) return Component.translatable("message.adv_rocketry.station_command.no_owner");
        return Component.literal(server.services()
                .nameToIdCache()
                .get(station.owner)
                .map(NameAndId::name)
                .orElse(station.owner.toString()));
    }

    private static int give(CommandSourceStack source, long id, ServerPlayer player) {
        if (!GalaxyData.get(source.getServer()).stations.containsKey(id)) {
            source.sendFailure(Texts.translate("message.adv_rocketry.station_command.unknown", id));
            return 0;
        }
        player.getInventory().placeItemBackInInventory(StationRecovery.chip(id), Prediction.SERVER_ONLY);
        source.sendSuccess(
                () -> Texts.translate("message.adv_rocketry.station_command.given", id, player.getDisplayName()), true);
        return 1;
    }
}
