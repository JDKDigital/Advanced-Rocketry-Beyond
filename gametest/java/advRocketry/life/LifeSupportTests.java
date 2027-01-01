package advRocketry.life;

import advRocketry.processing.ProcessingFluids;
import advRocketry.processing.ProcessingRegistry;
import advRocketry.space.GalaxyData;
import advRocketry.space.Planet;
import advRocketry.space.PlanetDefinition;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import advRocketry.transport.TransportRegistry;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

@GameTestHolder("adv_rocketry")
public final class LifeSupportTests {

    @GameTest(template = "empty")
    public static void oxygenRoomRejectsLeaks(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos start = helper.absolutePos(new BlockPos(5, 3, 5));
        for (int x = 0; x < 5; x++)
            for (int y = 0; y < 5; y++)
                for (int z = 0; z < 5; z++)
                    level.setBlock(
                            start.offset(x, y, z),
                            x == 0 || x == 4 || y == 0 || y == 4 || z == 0 || z == 4
                                    ? Blocks.GLASS.defaultBlockState()
                                    : Blocks.AIR.defaultBlockState(),
                            2);
        var sealed = SealedRooms.scan(level, start.offset(2, 2, 2));
        helper.assertTrue(sealed.size() == 27, "Sealed room volume is incorrect: " + sealed.size());
        BlockPos door = start.offset(4, 1, 2);
        level.setBlock(door, LifeSupportRegistry.AIRLOCK.get().defaultBlockState(), 2);
        level.setBlock(
                door.above(),
                LifeSupportRegistry.AIRLOCK
                        .get()
                        .defaultBlockState()
                        .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER),
                2);
        helper.assertTrue(
                SealedRooms.scan(level, start.offset(2, 2, 2)).size() == 27, "Closed airlock did not seal the room");
        level.setBlock(door, level.getBlockState(door).setValue(BlockStateProperties.OPEN, true), 2);
        level.setBlock(door.above(), level.getBlockState(door.above()).setValue(BlockStateProperties.OPEN, true), 2);
        helper.assertTrue(
                SealedRooms.scan(level, start.offset(2, 2, 2)).isEmpty(), "Open airlock did not expose the room");
        level.setBlock(door, level.getBlockState(door).setValue(BlockStateProperties.OPEN, false), 2);
        level.setBlock(door.above(), level.getBlockState(door.above()).setValue(BlockStateProperties.OPEN, false), 2);
        BlockPos pipeGap = start.offset(0, 2, 2);
        level.setBlock(pipeGap, Blocks.AIR.defaultBlockState(), 2);
        helper.assertTrue(SealedRooms.scan(level, start.offset(2, 2, 2)).isEmpty(), "Open pipe frame did not leak");
        for (BlockPos frame : new BlockPos[] {pipeGap.above(), pipeGap.below(), pipeGap.north(), pipeGap.south()})
            level.setBlock(frame, LifeSupportRegistry.PIPE_SEALER.get().defaultBlockState(), 2);
        helper.assertTrue(
                SealedRooms.scan(level, start.offset(2, 2, 2)).size() == 27,
                "Original four-piece pipe sealer frame did not close the gap");
        for (var kind : TransportRegistry.Kind.values()) {
            level.setBlock(pipeGap, TransportRegistry.ALL.get(kind).get().defaultBlockState(), 2);
            helper.assertTrue(
                    SealedRooms.scan(level, start.offset(2, 2, 2)).size() == 27,
                    "Pipe sealer frame must keep the room airtight around " + kind);
        }
        level.setBlock(pipeGap.above(), Blocks.GLASS.defaultBlockState(), 2);
        helper.assertTrue(
                SealedRooms.scan(level, start.offset(2, 2, 2)).isEmpty(), "Broken pipe sealer frame stayed airtight");
        level.setBlock(pipeGap, Blocks.GLASS.defaultBlockState(), 2);
        BlockPos ventPos = start.offset(0, 2, 2);
        level.setBlock(ventPos, LifeSupportRegistry.VENT.get().defaultBlockState(), 2);
        var vent = (OxygenBlockEntity) level.getBlockEntity(ventPos);
        vent.setRoom(sealed);
        vent.energy.receiveEnergy(1000, false);
        vent.tank.fill(
                new FluidStack(ProcessingFluids.DEFINITIONS.get("oxygen").source.get(), 1000),
                IFluidHandler.FluidAction.EXECUTE);
        vent.tick();
        helper.assertTrue(
                vent.active && SealedRooms.breathable(level, start.offset(2, 2, 2)),
                "Powered oxygen vent did not pressurize the room");
        helper.assertTrue(
                vent.getUpdatePacket() != null
                        && vent.getUpdateTag(level.registryAccess()).getBooleanOr("active", false),
                "Vent activity was not synchronized for client effects");
        BlockPos firstScrubber = ventPos.west();
        BlockPos secondScrubber = ventPos.north();
        level.setBlock(firstScrubber, LifeSupportRegistry.CARBON_SCRUBBER.get().defaultBlockState(), 2);
        level.setBlock(secondScrubber, LifeSupportRegistry.CARBON_SCRUBBER.get().defaultBlockState(), 2);
        var first = (CarbonScrubberBlockEntity) level.getBlockEntity(firstScrubber);
        var second = (CarbonScrubberBlockEntity) level.getBlockEntity(secondScrubber);
        first.cartridge.setStackInSlot(
                0,
                new ItemStack(ProcessingRegistry.PART_ITEMS
                        .get("carbon_scrubber_cartridge")
                        .get()));
        second.cartridge.setStackInSlot(
                0,
                new ItemStack(ProcessingRegistry.PART_ITEMS
                        .get("carbon_scrubber_cartridge")
                        .get()));
        helper.assertTrue(
                first.comparatorOutput() == 15 && first.useCharge(),
                "Original scrubber cartridge did not expose charge or accept wear");
        int oxygenBefore = vent.tank.getFluidAmount();
        int energyBefore = vent.energy.getEnergyStored();
        vent.tick();
        helper.assertTrue(
                vent.active
                        && vent.tank.getFluidAmount() == oxygenBefore
                        && vent.energy.getEnergyStored() == energyBefore - 21,
                "Two scrubbers did not exchange extra power for zero oxygen consumption");
        level.setBlock(start.offset(4, 2, 2), Blocks.AIR.defaultBlockState(), 2);
        helper.assertTrue(SealedRooms.scan(level, start.offset(2, 2, 2)).isEmpty(), "A leaking room remained sealed");
        vent.energy.setEnergy(0);
        vent.tick();
        helper.assertTrue(
                !vent.active && !vent.getUpdateTag(level.registryAccess()).getBooleanOr("active", false),
                "An unpowered vent continued supplying oxygen or its client effect");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void atmosphereImmunityStaysOnItsPlanet(GameTestHelper helper) {
        var json = """
                {"name": "Hot", "star": "test:star", "temperature": 500,
                 "atmosphere_immune": ["minecraft:blaze", "#minecraft:skeletons", "minecraft:player", "test:missing"]}
                """;
        var definition = PlanetDefinition.CODEC
                .parse(JsonOps.INSTANCE, JsonParser.parseString(json))
                .getOrThrow();
        var hot = Planet.load(
                definition.create(9990, Identifier.parse("test:hot"), 0, -1).save());
        helper.assertTrue(
                PlanetEnvironment.atmosphereBypass(hot, EntityType.BLAZE)
                        && PlanetEnvironment.atmosphereBypass(hot, EntityType.SKELETON),
                "The planet lost its immune mobs");
        helper.assertTrue(
                !PlanetEnvironment.atmosphereBypass(hot, EntityType.PLAYER)
                        && !PlanetEnvironment.atmosphereBypass(hot, EntityType.PIG)
                        && !PlanetEnvironment.atmosphereBypass(new Planet(9991, "Other"), EntityType.BLAZE),
                "Immunity reached a player, an unlisted mob or another planet");
        var level = helper.getLevel();
        var planet = GalaxyData.get(level.getServer()).planet(level);
        int temperature = planet.temperature;
        long time = level.getGameTime();
        var data = (ServerLevelData) level.getServer().overworld().getLevelData();
        try {
            planet.temperature = 500;
            planet.atmosphereImmune.addAll(hot.atmosphereImmune);
            data.setGameTime(time + Math.floorMod(-time, 20));
            helper.assertTrue(survives(helper, EntityType.BLAZE), "An immune mob could not spawn or was hurt");
            helper.assertTrue(!survives(helper, EntityType.PIG), "An unlisted mob could spawn unharmed");
        } finally {
            planet.temperature = temperature;
            planet.atmosphereImmune.clear();
            data.setGameTime(time);
        }
        helper.succeed();
    }

    private static boolean survives(GameTestHelper helper, EntityType<? extends Mob> type) {
        var level = helper.getLevel();
        var mob = type.create(level, EntitySpawnReason.NATURAL);
        mob.setPos(helper.absolutePos(new BlockPos(3, 3, 3)).atY(240).getCenter());
        var spawn = new MobSpawnEvent.PositionCheck(mob, level, EntitySpawnReason.NATURAL, null);
        PlanetEnvironment.checkSpawn(spawn);
        PlanetEnvironment.tickLiving(new EntityTickEvent.Post(mob));
        boolean refused = spawn.getResult() == MobSpawnEvent.PositionCheck.Result.FAIL;
        boolean hurt = mob.getHealth() < mob.getMaxHealth();
        helper.assertTrue(refused == hurt, "Spawning and damage disagree about " + type);
        return !hurt;
    }
}
