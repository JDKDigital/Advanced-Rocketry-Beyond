package advRocketry.command;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.rocket.FlightDiagnostics;
import advRocketry.rocket.FlightRepair;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.network.chat.Component;

final class FlightCommands {
    private FlightCommands() {}

    static LiteralArgumentBuilder<CommandSourceStack> create() {
        return Commands.literal("flight")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("status")
                        .executes(context -> status(context.getSource()))
                        .then(Commands.argument("rocket", UuidArgument.uuid())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                        FlightDiagnostics.loaded(
                                                        context.getSource().getServer())
                                                .stream()
                                                .map(UUID::toString),
                                        builder))
                                .executes(context ->
                                        status(context.getSource(), UuidArgument.getUuid(context, "rocket")))))
                .then(Commands.literal("repair")
                        .executes(context -> repairable(context.getSource()))
                        .then(Commands.argument("rocket", UuidArgument.uuid())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                        FlightRepair.candidates(
                                                        context.getSource().getServer())
                                                .stream()
                                                .map(UUID::toString),
                                        builder))
                                .executes(context ->
                                        preview(context.getSource(), UuidArgument.getUuid(context, "rocket")))
                                .then(Commands.literal("confirm")
                                        .executes(context -> repair(
                                                context.getSource(), UuidArgument.getUuid(context, "rocket"))))));
    }

    private static int repairable(CommandSourceStack source) {
        List<UUID> rockets = FlightRepair.candidates(source.getServer());
        source.sendSuccess(
                () -> Component.literal(
                        rockets.isEmpty()
                                ? "No rocket needs repair"
                                : "Run /advancedrocketry flight repair <rocket> to see what would be done. A rocket whose place in space can be freed may still be in use"),
                false);
        for (UUID rocket : rockets) source.sendSuccess(() -> Component.literal(rocket.toString()), false);
        return rockets.size();
    }

    private static int preview(CommandSourceStack source, UUID id) {
        FlightRepair.Plan plan = FlightRepair.plan(source.getServer(), id);
        if (plan.action() == FlightRepair.Action.NONE) {
            source.sendFailure(Component.literal(plan.description()));
            return 0;
        }
        source.sendSuccess(
                () -> Component.literal(plan.description() + " Add confirm to the command to do this"), false);
        return 1;
    }

    private static int repair(CommandSourceStack source, UUID id) {
        try {
            String result = FlightRepair.apply(source.getServer(), id);
            if (result == null) return preview(source, id);
            source.sendSuccess(() -> Component.literal(result), true);
            return 1;
        } catch (IllegalStateException error) {
            source.sendFailure(Component.literal(error.getMessage()));
            return 0;
        }
    }

    private static int status(CommandSourceStack source) {
        List<String> rockets = FlightDiagnostics.report(source.getServer());
        source.sendSuccess(
                () -> Component.literal("seamlessCrewedLaunches=" + AdvancedRocketryConfig.seamlessCrewedLaunches()
                        + ", experimentalSpaceFlight="
                        + AdvancedRocketryConfig.experimentalSpaceFlight()
                        + ", guidedSeamlessFlights="
                        + AdvancedRocketryConfig.guidedSeamlessFlights()
                        + ", stationSeamlessFlights="
                        + AdvancedRocketryConfig.stationSeamlessFlights()
                        + ", reentryHazards="
                        + AdvancedRocketryConfig.reentryHazards() + ", loaded rockets=" + rockets.size()),
                false);
        source.sendSuccess(() -> Component.literal(FlightDiagnostics.summary(source.getServer())), false);
        for (String rocket : rockets) source.sendSuccess(() -> Component.literal(rocket), false);
        return rockets.size();
    }

    private static int status(CommandSourceStack source, UUID id) {
        String rocket = FlightDiagnostics.report(source.getServer(), id);
        if (rocket == null) {
            source.sendFailure(Component.literal("Rocket " + id + " is not loaded"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal(rocket), false);
        return 1;
    }
}
