// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.rocket;

import advRocketry.DataMaps;
import advRocketry.Main;
import advRocketry.util.Texts;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

/** Parses the original per-engine fuel fluid lists and fuel-point multipliers. */
public final class RocketFuelRegistry {
    public static final int FE_PER_FUEL_POINT = 100;
    private static final Identifier NO_FLUID = BuiltInRegistries.FLUID.getKey(Fluids.EMPTY);

    private RocketFuelRegistry() {}

    public static Component amount(RocketPartBlock.Fuel type, long amount) {
        return Texts.translate(
                type == RocketPartBlock.Fuel.ELECTRIC
                        ? "gui.adv_rocketry.machine.energy"
                        : "gui.adv_rocketry.machine.millibuckets",
                String.format(Locale.ROOT, "%,d", amount));
    }

    public static Identifier fluidId(FluidStack stack) {
        return BuiltInRegistries.FLUID.getKey(stack.getFluid());
    }

    public static double multiplier(RocketPartBlock.Fuel type, Identifier fluid) {
        if (type == RocketPartBlock.Fuel.ELECTRIC) return 1d / FE_PER_FUEL_POINT;
        return BuiltInRegistries.FLUID
                .get(fluid)
                .map(holder -> multiplier(type, holder.getData(DataMaps.ROCKET_PROPELLANT)))
                .orElse(0d);
    }

    private static double multiplier(RocketPartBlock.Fuel type, DataMaps.Propellant propellant) {
        if (propellant == null) return 0;
        Optional<Float> value =
                switch (type) {
                    case MONOPROPELLANT -> propellant.monopropellant();
                    case NUCLEAR -> propellant.nuclear();
                    case ELECTRIC -> Optional.empty();
                };
        return value.orElse(0f);
    }

    public static Identifier defaultFluid(RocketPartBlock.Fuel type) {
        if (type == RocketPartBlock.Fuel.ELECTRIC) return NO_FLUID;
        var preferred = Identifier.fromNamespaceAndPath(
                Main.MODID, type == RocketPartBlock.Fuel.NUCLEAR ? "hydrogen" : "rocket_fuel");
        if (multiplier(type, preferred) > 0) return preferred;
        return BuiltInRegistries.FLUID.getDataMap(DataMaps.ROCKET_PROPELLANT).keySet().stream()
                .map(ResourceKey::identifier)
                .filter(fluid -> multiplier(type, fluid) > 0)
                .sorted()
                .findFirst()
                .orElse(BuiltInRegistries.FLUID.getKey(Fluids.EMPTY));
    }

    public static int nuclearThrust(Identifier fluid) {
        return BuiltInRegistries.FLUID
                .get(fluid)
                .map(holder -> holder.getData(DataMaps.ROCKET_PROPELLANT))
                .filter(fuel -> fuel.nuclear().isPresent())
                .map(DataMaps.Propellant::nuclearThrust)
                .orElse(0);
    }

    public static int cost(int fuelPoints, RocketPartBlock.Fuel type, Identifier fluid) {
        double multiplier = multiplier(type, fluid);
        return (int) Math.ceil(fuelPoints / (multiplier > 0 ? multiplier : 1));
    }

    public static double availablePoints(int millibuckets, double carry, RocketPartBlock.Fuel type, Identifier fluid) {
        double multiplier = multiplier(type, fluid);
        return (millibuckets - carry) * multiplier;
    }

    public static double unroundedCost(int fuelPoints, double carry, RocketPartBlock.Fuel type, Identifier fluid) {
        double multiplier = multiplier(type, fluid);
        return fuelPoints / (multiplier > 0 ? multiplier : 1) + carry;
    }

    public static boolean allowed(RocketPartBlock.Fuel type, FluidStack stack) {
        return type != RocketPartBlock.Fuel.ELECTRIC && !stack.isEmpty() && multiplier(type, fluidId(stack)) > 0;
    }
}
