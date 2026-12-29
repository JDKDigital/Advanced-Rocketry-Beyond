package advRocketry.orbit;

import advRocketry.processing.ProcessingRegistry;
import advRocketry.rocket.RocketEntity;
import advRocketry.rocket.RocketRegistry;
import advRocketry.rocket.RocketStructure;
import advRocketry.rocket.TransferSaves;
import advRocketry.space.GalaxyData;
import advRocketry.space.PlanetRuntime;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.entity.ChunkEntities;
import net.minecraft.world.phys.AABB;

@GameTestHolder("adv_rocketry")
public final class LandingPadTests {
    @GameTest(template = "empty")
    public static void landingPadRegistersAndProgramsReturnTarget(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        GalaxyData galaxy = GalaxyData.get(server);
        var space = PlanetRuntime.create(server, galaxy.planets.get(GalaxyData.SPACE_ID));
        BlockPos pos = helper.absolutePos(new BlockPos(5, 4, 5)).atY(120);
        space.getChunkAt(pos);
        Station station = new Station();
        station.deployed = true;
        station.orbitPlanet = GalaxyData.EARTH_ID;
        station.x = pos.getX();
        station.y = pos.getY();
        station.z = pos.getZ();
        long id = galaxy.newStation(station);
        space.setBlock(pos, OrbitalRegistry.LANDING_PAD.get().defaultBlockState(), 2);
        var pad = (LandingPadBlockEntity) space.getBlockEntity(pos);
        pad.rename("Home");
        helper.assertTrue(
                "Home".equals(galaxy.stations.get(id).landingPads.get(pos.asLong()))
                        && LandingPadLogic.arrivalPad(space, galaxy.stations.get(id))
                                .equals(pos),
                "Station did not register its named landing pad");
        ItemStack linker =
                new ItemStack(ProcessingRegistry.PART_ITEMS.get("linker").get());
        LinkerItem.setTarget(linker, LinkTarget.EMPTY.withPosition(GlobalPos.of(space.dimension(), pos)));
        pad.linker.setStackInSlot(0, linker);
        LandingPadLogic.Target override = LandingPadLogic.override(space, pos.above(), galaxy);
        helper.assertTrue(
                override != null
                        && override.planet() == GalaxyData.SPACE_ID
                        && override.stationId() == id
                        && override.x() == pos.getX() + .5,
                "Programmed landing pad did not override rocket coordinates");
        space.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        helper.assertTrue(
                !galaxy.stations.get(id).landingPads.containsKey(pos.asLong()), "Broken landing pad stayed registered");
        galaxy.stations.remove(id);
        galaxy.setDirty();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void rocketSavedInAnUnloadedChunkOccupiesItsPad(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var space = PlanetRuntime.create(server, GalaxyData.get(server).planets.get(GalaxyData.SPACE_ID));
        BlockPos pos = helper.absolutePos(new BlockPos(5, 4, 5)).atY(120).offset(4000, 0, 4000);
        ChunkPos chunk = ChunkPos.containing(pos);
        space.getChunkAt(pos);
        space.setBlock(pos, OrbitalRegistry.LANDING_PAD.get().defaultBlockState(), 2);
        var structure = new RocketStructure();
        structure.width = structure.depth = structure.height = 1;
        structure.cells.add(
                new RocketStructure.Cell(BlockPos.ZERO, Blocks.IRON_BLOCK.defaultBlockState(), new CompoundTag()));
        var parked = RocketRegistry.ROCKET.get().create(space, EntitySpawnReason.COMMAND);
        parked.initialize(structure, pos.above());
        helper.assertTrue(LandingPadLogic.available(space, pos, null), "An empty pad was not available");
        helper.assertTrue(
                !space.entityManager.areEntitiesLoaded(chunk.pack()),
                "The parked rocket's chunk already had its entities");
        space.entityManager.permanentStorage.storeEntities(new ChunkEntities<>(chunk, List.of(parked)));
        boolean available = LandingPadLogic.available(space, pos, null);
        boolean own = LandingPadLogic.available(space, pos, parked);
        boolean beside = TransferSaves.savedRocketIn(space, new AABB(pos.east(4)), null);
        space.entityManager.permanentStorage.storeEntities(new ChunkEntities<>(chunk, List.of()));
        space.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        helper.assertTrue(!available, "A pad with a saved rocket on it was available");
        helper.assertTrue(own, "A rocket's own saved copy kept it off its pad");
        helper.assertTrue(!beside, "A saved rocket occupied the space beside its pad");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void largeRocketNeedsRoomAroundItsPad(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var space = PlanetRuntime.create(server, GalaxyData.get(server).planets.get(GalaxyData.SPACE_ID));
        BlockPos pos = helper.absolutePos(new BlockPos(5, 4, 5)).atY(120).offset(5000, 0, 5000);
        space.getChunkAt(pos);
        space.setBlock(pos, OrbitalRegistry.LANDING_PAD.get().defaultBlockState(), 2);
        RocketEntity parked = parkedRocket(space, 3, pos.offset(4, 1, -1));
        space.addFreshEntity(parked);
        RocketEntity small = parkedRocket(space, 3, pos.offset(-1, 1, -1));
        RocketEntity large = parkedRocket(space, 9, pos.offset(-4, 1, -4));
        RocketEntity centred = parkedRocket(space, 9, pos.offset(-4, 1, -4));
        centred.structure().cells.clear();
        for (BlockPos corner : List.of(new BlockPos(3, 0, 3), new BlockPos(5, 0, 5)))
            centred.structure()
                    .cells
                    .add(new RocketStructure.Cell(corner, Blocks.IRON_BLOCK.defaultBlockState(), new CompoundTag()));
        boolean centredFits = LandingPadLogic.available(space, pos, centred);
        boolean smallFits = LandingPadLogic.available(space, pos, small);
        boolean largeFits = LandingPadLogic.available(space, pos, large);
        parked.discard();
        boolean largeAlone = LandingPadLogic.available(space, pos, large);
        space.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        helper.assertTrue(smallFits, "A small rocket could not use a pad beside a parked rocket");
        helper.assertTrue(centredFits, "A small rocket built on a large launch pad could not use the pad");
        helper.assertTrue(!largeFits, "A large rocket could land inside the rocket parked beside its pad");
        helper.assertTrue(largeAlone, "A large rocket could not use a free pad");
        helper.succeed();
    }

    private static RocketEntity parkedRocket(ServerLevel level, int size, BlockPos origin) {
        var structure = new RocketStructure();
        structure.width = structure.depth = size;
        structure.height = 1;
        for (BlockPos corner : List.of(BlockPos.ZERO, new BlockPos(size - 1, 0, size - 1)))
            structure.cells.add(
                    new RocketStructure.Cell(corner, Blocks.IRON_BLOCK.defaultBlockState(), new CompoundTag()));
        var rocket = RocketRegistry.ROCKET.get().create(level, EntitySpawnReason.MOB_SUMMONED);
        rocket.initialize(structure, origin);
        return rocket;
    }
}
