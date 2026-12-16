package advRocketry.command;

import advRocketry.space.GalaxyData;
import advRocketry.space.Planet;
import advRocketry.space.PlanetRuntime;
import advRocketry.util.Texts;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;

public final class PlanetTeleport {
    static final SuggestionProvider<CommandSourceStack> PLANETS =
            (context, builder) -> SharedSuggestionProvider.suggestResource(
                    GalaxyData.get(context.getSource().getServer()).planets.values().stream()
                            .filter(Planet::landable)
                            .map(planet -> planet.dimension),
                    builder);

    private PlanetTeleport() {}

    static int teleport(CommandSourceStack source, Identifier id) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        GalaxyData galaxy = GalaxyData.get(source.getServer());
        Planet planet = galaxy.byDimension(id);
        if (planet == null)
            planet = galaxy.planets.values().stream()
                    .filter(candidate -> id.equals(candidate.location))
                    .findFirst()
                    .orElse(null);
        if (planet == null) {
            source.sendFailure(Texts.translate("message.adv_rocketry.tp.unknown_planet", id.toString()));
            return 0;
        }
        if (!planet.landable()) {
            source.sendFailure(Texts.translate("message.adv_rocketry.tp.not_landable", planet.name));
            return 0;
        }
        ServerLevel level = PlanetRuntime.create(source.getServer(), planet);
        level.getChunk(0, 0);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
        if (y <= level.getMinY()) y = Math.min(level.getMaxY() - 1, 128);
        player.teleportTo(level, 0.5, y, 0.5, Set.of(), player.getYRot(), player.getXRot(), true);
        String name = planet.name;
        source.sendSuccess(() -> Texts.translate("message.adv_rocketry.tp.teleported", name), true);
        return 1;
    }
}
