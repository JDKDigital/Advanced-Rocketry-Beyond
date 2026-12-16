package advRocketry.life;

import advRocketry.TestTags;
import advRocketry.processing.ProcessingFluids;
import advRocketry.processing.ProcessingRecipe;
import advRocketry.processing.ProcessingRecipes;
import advRocketry.processing.ProcessingRegistry;
import advRocketry.rocket.RocketFuelRegistry;
import advRocketry.rocket.RocketPartBlock;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

@GameTestHolder("adv_rocketry")
public final class CommonGasTests {
    @GameTest(template = "empty")
    public static void datapackOutputIdSurvivesRecipeExecution(GameTestHelper helper) {
        var recipe = (ProcessingRecipe)
                ProcessingRecipes.byId(helper.getLevel(), Identifier.parse("adv_rocketry:processing/hydrogenoxygen"))
                        .orElseThrow()
                        .value();
        var ops = helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        var json = ProcessingRecipe.CODEC.encodeStart(ops, recipe).getOrThrow().getAsJsonObject();
        json.getAsJsonArray("fluid_outputs").get(0).getAsJsonObject().addProperty("id", "minecraft:water");
        var overridden = ProcessingRecipe.CODEC.parse(ops, json).getOrThrow();
        var output = overridden.roll(RandomSource.create()).fluids();
        helper.assertTrue(
                output.get(0).is(Fluids.WATER) && output.get(0).getAmount() == 100,
                "Recipe output override reverted to AR fluid");
        helper.assertTrue(output.get(1).is(ProcessingFluids.oxygen()), "Unchanged output was altered");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void foreignGasFillsCountsAndConsumes(GameTestHelper helper) {
        try (var oxygenTag = TestTags.add(
                        BuiltInRegistries.FLUID, ProcessingFluids.OXYGEN, Fluids.WATER.builtInRegistryHolder());
                var hydrogenTag = TestTags.add(
                        BuiltInRegistries.FLUID, ProcessingFluids.HYDROGEN, Fluids.LAVA.builtInRegistryHolder())) {
            ItemStack armor = new ItemStack(LifeSupportRegistry.CHEST.get());
            SpaceSuitItem suit = (SpaceSuitItem) armor.getItem();
            ItemStack tank = new ItemStack(ProcessingRegistry.PART_ITEMS
                    .get("portable_pressure_tank_steel")
                    .get());
            suit.inventory(armor).setStackInSlot(0, tank.copy());
            suit.inventory(armor).setStackInSlot(2, tank.copy());
            helper.assertTrue(
                    suit.transferOxygen(armor, new FluidStack(Fluids.WATER, 30), true) == 30,
                    "Foreign oxygen rejected");
            helper.assertTrue(suit.oxygen(armor) == 30 && suit.oxygenCapacity(armor) > 0, "Foreign oxygen not counted");
            helper.assertTrue(
                    suit.transferOxygen(armor, new FluidStack(Fluids.LAVA, 20), true) == 20,
                    "Foreign hydrogen rejected");
            helper.assertTrue(
                    suit.consumeGas(armor, ProcessingFluids.OXYGEN, 7) == 7 && suit.oxygen(armor) == 23,
                    "Tagged breathing failed");
            helper.assertTrue(
                    suit.consumeGas(armor, ProcessingFluids.HYDROGEN, 6) == 6,
                    "Tagged jetpack fuel consumption failed");
            var stored = ((PressureTankItem) tank.getItem())
                    .handler(suit.inventory(armor).getStackInSlot(2))
                    .getFluid();
            helper.assertTrue(stored.is(Fluids.LAVA) && stored.getAmount() == 14, "Gas identity or amount changed");
            var vent = new OxygenBlockEntity(
                    BlockPos.ZERO, LifeSupportRegistry.VENT.get().defaultBlockState());
            helper.assertTrue(
                    vent.tank.fill(new FluidStack(Fluids.WATER, 25), IFluidHandler.FluidAction.SIMULATE) == 25
                            && vent.tank.isEmpty(),
                    "Vent simulation failed");
            helper.assertTrue(
                    vent.tank.fill(new FluidStack(Fluids.LAVA, 25), IFluidHandler.FluidAction.EXECUTE) == 0,
                    "Vent accepted hydrogen");
            helper.assertTrue(
                    vent.tank.fill(new FluidStack(Fluids.WATER, 25), IFluidHandler.FluidAction.EXECUTE) == 25,
                    "Vent rejected tagged oxygen");
            var charger = new OxygenBlockEntity(
                    BlockPos.ZERO, LifeSupportRegistry.CHARGER.get().defaultBlockState());
            helper.assertTrue(
                    charger.tank.fill(new FluidStack(Fluids.LAVA, 25), IFluidHandler.FluidAction.EXECUTE) == 25,
                    "Charger rejected tagged hydrogen");
            var recipe = (ProcessingRecipe)
                    ProcessingRecipes.byId(helper.getLevel(), Identifier.parse("adv_rocketry:processing/rocketfuel"))
                            .orElseThrow()
                            .value();
            helper.assertTrue(
                    recipe.fluidInputs().get(0).test(new FluidStack(Fluids.WATER, 10))
                            && recipe.fluidInputs().get(1).test(new FluidStack(Fluids.LAVA, 10)),
                    "Rocket fuel recipe rejects foreign tagged gases");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void rocketPropellantDefaultsExpandTags(GameTestHelper helper) {
        var hydrogen = new FluidStack(
                ProcessingFluids.DEFINITIONS.get("hydrogen").flowing.get(), 100);
        var oxygen = new FluidStack(
                ProcessingFluids.DEFINITIONS.get("oxygen").flowing.get(), 100);
        helper.assertTrue(
                RocketFuelRegistry.allowed(RocketPartBlock.Fuel.NUCLEAR, hydrogen),
                "Hydrogen tag data map did not expand");
        helper.assertTrue(
                !RocketFuelRegistry.allowed(RocketPartBlock.Fuel.NUCLEAR, oxygen),
                "Oxygen accepted as default nuclear propellant");
        helper.succeed();
    }
}
