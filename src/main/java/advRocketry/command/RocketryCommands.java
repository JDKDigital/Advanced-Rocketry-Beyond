package advRocketry.command;

import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

public final class RocketryCommands {
    private RocketryCommands() {}

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher()
                .register(Commands.literal("advancedrocketry")
                        .then(Commands.literal("showcase")
                                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                                .executes(context -> Showcase.build(context.getSource())))
                        .then(StationCommands.create())
                        .then(FlightCommands.create())
                        .then(Commands.literal("tp")
                                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                                .then(Commands.argument("planet", IdentifierArgument.id())
                                        .suggests(PlanetTeleport.PLANETS)
                                        .executes(context -> PlanetTeleport.teleport(
                                                context.getSource(), IdentifierArgument.getId(context, "planet"))))));
    }
}
