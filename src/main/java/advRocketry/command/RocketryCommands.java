package advRocketry.command;

import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

public final class RocketryCommands {
    private RocketryCommands() {}

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher()
                .register(Commands.literal("advancedrocketry")
                        .then(Commands.literal("showcase")
                                .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                                .executes(context -> Showcase.build(context.getSource())))
                        .then(StationCommands.create())
                        .then(Commands.literal("tp")
                                .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                                .then(Commands.argument("planet", ResourceLocationArgument.id())
                                        .suggests(PlanetTeleport.PLANETS)
                                        .executes(context -> PlanetTeleport.teleport(
                                                context.getSource(),
                                                ResourceLocationArgument.getId(context, "planet"))))));
    }
}
