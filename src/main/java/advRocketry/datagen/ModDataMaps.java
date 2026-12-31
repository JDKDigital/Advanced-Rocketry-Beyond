package advRocketry.datagen;

import advRocketry.DataMaps;
import advRocketry.api.Hazard;
import advRocketry.api.HazardProtection;
import advRocketry.api.HelmetDisplay;
import advRocketry.orbit.HorizonModules;
import advRocketry.processing.ProcessingFluids;
import advRocketry.rocket.RocketPartBlock;
import advRocketry.rocket.RocketPartStats;
import advRocketry.space.BiomeMaterials;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.data.DataMapProvider;
import net.neoforged.neoforge.registries.datamaps.builtin.Compostable;
import net.neoforged.neoforge.registries.datamaps.builtin.FurnaceFuel;
import net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps;

final class ModDataMaps extends DataMapProvider {
    ModDataMaps(PackOutput output, CompletableFuture<HolderLookup.Provider> lookup) {
        super(output, lookup);
    }

    private static Identifier id(String id) {
        return Identifier.parse(id);
    }

    @Override
    protected void gather(HolderLookup.Provider provider) {
        var compost = builder(NeoForgeDataMaps.COMPOSTABLES);
        BiomeMaterials.PLANTS.forEach((name, habitat) -> {
            if (!habitat.equals("heat") && !habitat.equals("mineral"))
                compost.add(BiomeMaterials.id(name), new Compostable(.3f), false);
        });
        compost.add(BiomeMaterials.id("rootwood_leaves"), new Compostable(.3f), false);
        compost.add(BiomeMaterials.id("rootwood_sapling"), new Compostable(.3f), false);
        compost.add(BiomeMaterials.id("alien_leaves"), new Compostable(.3f), false);
        compost.add(BiomeMaterials.id("alien_sapling"), new Compostable(.3f), false);
        builder(NeoForgeDataMaps.FURNACE_FUELS).add(BiomeMaterials.id("charcoal_log"), new FurnaceFuel(1600), false);
        builder(DataMaps.PROCESSING_TIME)
                .add(id("adv_rocketry:gold_coil"), .9f, false)
                .add(id("adv_rocketry:aluminum_coil"), .8f, false)
                .add(id("adv_rocketry:titanium_coil"), .75f, false)
                .add(id("adv_rocketry:iridium_coil"), .5f, false);
        var fuel = builder(DataMaps.BLACK_HOLE_FUEL);
        for (String item :
                new String[] {"minecraft:stone", "minecraft:dirt", "minecraft:netherrack", "minecraft:cobblestone"})
            fuel.add(id(item), new DataMaps.BlackHoleFuel(1), false);
        builder(DataMaps.ROCKET_PROPELLANT)
                .add(
                        ProcessingFluids.ROCKET_FUEL,
                        new DataMaps.Propellant(
                                Optional.of(2f), Optional.empty(), DataMaps.Propellant.DEFAULT_NUCLEAR_THRUST),
                        false)
                .add(
                        ProcessingFluids.HYDROGEN,
                        new DataMaps.Propellant(
                                Optional.empty(), Optional.of(1f), DataMaps.Propellant.DEFAULT_NUCLEAR_THRUST),
                        false);
        builder(DataMaps.GAS_GIANT_GAS)
                .add(id("adv_rocketry:hydrogen"), new DataMaps.GasGiantGas(1.25f, 16, 1), false)
                .add(id("adv_rocketry:helium"), new DataMaps.GasGiantGas(1.25f, 16, .9f), false)
                .add(id("adv_rocketry:helium3"), new DataMaps.GasGiantGas(1.25f, 16, .2f), false)
                .add(id("adv_rocketry:oxygen"), new DataMaps.GasGiantGas(0, 1.24f, 1), false)
                .add(id("adv_rocketry:nitrogen"), new DataMaps.GasGiantGas(0, 1.24f, 1), false)
                .add(id("adv_rocketry:ammonia"), new DataMaps.GasGiantGas(0, 1.24f, .75f), false)
                .add(id("adv_rocketry:methane"), new DataMaps.GasGiantGas(0, 1.24f, .25f), false);
        builder(DataMaps.SATELLITE_MODULE)
                .add(id("adv_rocketry:basic_satellite_solar_panel"), new DataMaps.SatelliteModule(32, 0, 0), false)
                .add(id("adv_rocketry:large_satellite_solar_panel"), new DataMaps.SatelliteModule(160, 0, 0), false)
                .add(
                        id("adv_rocketry:horizon_satellite_module"),
                        new DataMaps.SatelliteModule(0, 0, 0, HorizonModules.DEFAULT_BONUS),
                        false)
                .add(id("adv_rocketry:battery"), new DataMaps.SatelliteModule(0, 10000, 0), false)
                .add(id("adv_rocketry:advanced_battery"), new DataMaps.SatelliteModule(0, 40000, 0), false)
                .add(id("adv_rocketry:item_data_storage"), new DataMaps.SatelliteModule(0, 0, 1000), false);
        builder(DataMaps.ROCKET_ENGINE)
                .add(
                        id("adv_rocketry:rocket_motor"),
                        new RocketPartStats.Engine(RocketPartBlock.Fuel.MONOPROPELLANT, 10, 1),
                        false)
                .add(
                        id("adv_rocketry:advanced_rocket_motor"),
                        new RocketPartStats.Engine(RocketPartBlock.Fuel.MONOPROPELLANT, 50, 3),
                        false)
                .add(
                        id("adv_rocketry:nuclear_rocket_motor"),
                        new RocketPartStats.Engine(RocketPartBlock.Fuel.NUCLEAR, 0, 1),
                        false)
                .add(
                        id("adv_rocketry:electric_rocket_motor"),
                        new RocketPartStats.Engine(RocketPartBlock.Fuel.ELECTRIC, 80, 3),
                        false);
        builder(DataMaps.ROCKET_TANK)
                .add(
                        id("adv_rocketry:fuel_tank"),
                        new RocketPartStats.Tank(RocketPartBlock.Fuel.MONOPROPELLANT, RocketPartStats.DEFAULT_CAPACITY),
                        false)
                .add(
                        id("adv_rocketry:nuclear_fuel_tank"),
                        new RocketPartStats.Tank(RocketPartBlock.Fuel.NUCLEAR, RocketPartStats.DEFAULT_CAPACITY),
                        false)
                .add(
                        id("adv_rocketry:energy_cell_tank"),
                        new RocketPartStats.Tank(RocketPartBlock.Fuel.ELECTRIC, 200000),
                        false);
        var airless = new HazardProtection(Set.of(Hazard.VACUUM));
        builder(DataMaps.HAZARD_PROTECTION)
                .add(id("adv_rocketry:space_helmet"), airless, false)
                .add(id("adv_rocketry:space_chestplate"), airless, false)
                .add(id("adv_rocketry:space_leggings"), airless, false)
                .add(id("adv_rocketry:space_boots"), airless, false)
                .add(id("adv_rocketry:thermal_lining"), new HazardProtection(Set.of(Hazard.HOT, Hazard.COLD)), false)
                .add(
                        id("adv_rocketry:reinforced_thermal_lining"),
                        new HazardProtection(Set.of(Hazard.SUPERHEATED, Hazard.EXTREME_COLD)),
                        false)
                .add(id("adv_rocketry:pressure_frame"), new HazardProtection(Set.of(Hazard.HIGH_PRESSURE)), false)
                .add(
                        id("adv_rocketry:reinforced_pressure_frame"),
                        new HazardProtection(Set.of(Hazard.SUPER_HIGH_PRESSURE)),
                        false);
        builder(DataMaps.HELMET_DISPLAY)
                .add(
                        id("adv_rocketry:atm_analyzer"),
                        new HelmetDisplay(Set.of(HelmetDisplay.Readout.ATMOSPHERE)),
                        false)
                .add(id("adv_rocketry:beacon_finder"), new HelmetDisplay(Set.of(HelmetDisplay.Readout.BEACONS)), false);
        builder(DataMaps.ROCKET_GUIDANCE)
                .add(id("adv_rocketry:guidance_computer"), RocketPartStats.Guidance.DEFAULT, false);
    }
}
