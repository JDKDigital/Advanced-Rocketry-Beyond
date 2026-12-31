package advRocketry.rocket;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.ModComponents;
import advRocketry.orbit.LinkTarget;
import advRocketry.orbit.LinkerItem;
import advRocketry.orbit.OrbitalRegistry;
import advRocketry.orbit.PlanetIdChipItem;
import advRocketry.orbit.Station;
import advRocketry.orbit.StationLink;
import advRocketry.processing.ProcessingRegistry;
import advRocketry.space.GalaxyData;
import advRocketry.space.Planet;
import advRocketry.space.PlanetRuntime;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import advRocketry.util.TagIo;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@GameTestHolder("adv_rocketry")
public final class FlightOwnershipTests {
    private static ModConfigSpec.BooleanValue setting(String name) throws ReflectiveOperationException {
        Field field = AdvancedRocketryConfig.class.getDeclaredField(name);
        field.setAccessible(true);
        return (ModConfigSpec.BooleanValue) field.get(null);
    }

    private static ServerPlayer player(MinecraftServer server, String name) {
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name), false);
        var player = new ServerPlayer(server, server.overworld(), cookie.gameProfile(), cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        return player;
    }

    private static final class Flight implements AutoCloseable {
        final MinecraftServer server;
        final ServerLevel earth;
        final ServerLevel space;
        final List<ServerPlayer> crew = new ArrayList<>();
        final UUID ship;
        final boolean oldSeamless = setting("SEAMLESS_CREWED_LAUNCHES").get();
        final boolean oldFree = setting("EXPERIMENTAL_SPACE_FLIGHT").get();

        Flight(GameTestHelper helper, int site) throws ReflectiveOperationException {
            server = helper.getLevel().getServer();
            earth = server.overworld();
            space = PlanetRuntime.create(server, GalaxyData.get(server).planets.get(GalaxyData.SPACE_ID));
            setting("SEAMLESS_CREWED_LAUNCHES").set(true);
            setting("EXPERIMENTAL_SPACE_FLIGHT").set(true);
            RocketStructure structure = new RocketStructure();
            structure.seats = 2;
            structure.width = 2;
            structure.depth = 1;
            structure.height = 2;
            structure.thrust = 1000;
            structure.capacity = 1000;
            structure.cells.add(new RocketStructure.Cell(
                    BlockPos.ZERO,
                    RocketRegistry.PARTS.get("guidance_computer").get().defaultBlockState(),
                    new CompoundTag()));
            for (int seat = 0; seat < 2; seat++)
                structure.cells.add(new RocketStructure.Cell(
                        new BlockPos(seat, 1, 0),
                        RocketRegistry.PARTS.get("seat").get().defaultBlockState(),
                        new CompoundTag()));
            BlockPos start = new BlockPos(30000 + site * 512, 600, 30000);
            earth.getChunkAt(start);
            RocketEntity rocket = RocketRegistry.ROCKET.get().create(earth, EntitySpawnReason.LOAD);
            rocket.initialize(structure, start);
            rocket.propellant = 700;
            rocket.missionCargo.add(new ItemStack(Items.EMERALD, 5));
            rocket.freeLaunch = true;
            rocket.launchX = rocket.getX();
            rocket.launchZ = rocket.getZ();
            rocket.sync(RocketEntity.FLIGHT, 1);
            ship = rocket.getUUID();
            if (!earth.addFreshEntity(rocket)) throw new IllegalStateException("not added");
            for (int rider = 0; rider < 2; rider++) {
                ServerPlayer player = player(server, "owner-" + site + "-" + rider);
                player.teleportTo(earth, rocket.getX(), rocket.getY(), rocket.getZ(), Set.of(), 0, 0, true);
                if (!player.startRiding(rocket)) throw new IllegalStateException("could not board");
                crew.add(player);
            }
        }

        FlightOwnership index() {
            return FlightOwnership.of(server);
        }

        RocketEntity rocket() {
            return RocketEntity.loaded(server, ship);
        }

        long copies() {
            return RocketEntity.loaded(server)
                    .filter(rocket -> rocket.getUUID().equals(ship))
                    .count();
        }

        void save() {
            TransferSaves.flush(server);
            FlightOwnership.settle(server);
        }

        FlightRecord disk() throws IOException {
            var reading = index().journal.read(ship);
            if (reading.entry() == null) throw new IOException(reading.problem());
            return FlightRecord.load(ship, reading.entry().data());
        }

        String check(ServerLevel level, int flight) {
            RocketEntity rocket = rocket();
            if (copies() != 1 || rocket == null) return "there are " + copies() + " ships";
            if (rocket.level() != level || rocket.flight() != flight)
                return "the ship is in " + rocket.level().dimension() + " with flight " + rocket.flight();
            if (!rocket.getPassengers().equals(crew)) return "seated crew is " + rocket.getPassengers();
            return rocket.propellant == 700
                            && rocket.missionCargo.size() == 1
                            && rocket.missionCargo.getFirst().getCount() == 5
                    ? null
                    : "fuel or cargo changed";
        }

        @Override
        public void close() throws ReflectiveOperationException, IOException {
            FlightOwnership.observer = step -> {};
            for (ServerPlayer player : crew) {
                player.stopRiding();
                server.getPlayerList().remove(player);
            }
            RocketEntity rocket = rocket();
            if (rocket != null) rocket.discard();
            for (int slot = 0; slot < 2; slot++)
                Files.deleteIfExists(index().journal.slot(ship, slot));
            FlightOwnership.replace(new FlightOwnership(server));
            setting("SEAMLESS_CREWED_LAUNCHES").set(oldSeamless);
            setting("EXPERIMENTAL_SPACE_FLIGHT").set(oldFree);
        }
    }

    private static void expect(GameTestHelper helper, String problem, String when) {
        helper.assertTrue(problem == null, when + ": " + problem);
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void protectedTransferSettlesOnOneSavedOwner(GameTestHelper helper) throws Exception {
        try (Flight flight = new Flight(helper, 0)) {
            RocketEntity departing = flight.rocket();
            ChunkPos departure = departing.chunkPosition();
            CompoundTag old = FlightOwnership.snapshot(departing);
            departing.enterSpaceFlight(flight.earth);
            expect(helper, flight.check(flight.space, 3), "After the transfer");
            RocketEntity arrived = flight.rocket();
            helper.assertTrue(
                    flight.disk().state() == FlightRecord.State.COMMITTED && FlightOwnership.holds(arrived),
                    "The ship was released before it was saved");
            Object frozen = TagIo.save(arrived);
            arrived.tick();
            helper.assertTrue(frozen.equals(TagIo.save(arrived)), "A held ship kept moving");
            flight.save();
            FlightRecord settled = flight.disk();
            helper.assertTrue(
                    settled.state() == FlightRecord.State.STABLE
                            && settled.snapshot() == null
                            && settled.berth().equals(arrived.blockPosition())
                            && settled.crew()
                                    .equals(flight.crew.stream()
                                            .map(ServerPlayer::getUUID)
                                            .toList())
                            && settled.epoch() == arrived.seamless.epoch()
                            && !FlightOwnership.holds(arrived),
                    "The transfer did not settle: " + settled.state());
            helper.assertTrue(
                    TransferSaves.savedEpoch(flight.space, arrived.chunkPosition(), flight.ship) == settled.epoch()
                            && TransferSaves.savedEpoch(flight.earth, departure, flight.ship) == -1,
                    "The disk does not hold exactly the arrived ship");
            RocketEntity stale = RocketRegistry.ROCKET.get().create(flight.earth, EntitySpawnReason.LOAD);
            stale.load(TagIo.input(stale.registryAccess(), old));
            helper.assertTrue(!flight.earth.addFreshEntity(stale), "An old copy was accepted");
            Path ignored = flight.index()
                    .journal
                    .slot(flight.ship, 0)
                    .resolveSibling("ignored")
                    .resolve(flight.ship + "-" + flight.earth.getGameTime() + ".nbt");
            helper.assertTrue(
                    NbtIo.readCompressed(ignored, NbtAccounter.unlimitedHeap()).equals(old),
                    "An old copy from another version was not kept");
            RocketEntity newer = RocketRegistry.ROCKET.get().create(flight.earth, EntitySpawnReason.LOAD);
            newer.load(TagIo.input(newer.registryAccess(), old));
            newer.seamless = newer.seamless.owned(settled.epoch() + 5);
            flight.earth.addFreshEntity(newer);
            helper.assertTrue(newer.suspended(), "A copy with an unknown owner number was usable");
            newer.supersede();
            expect(helper, flight.check(flight.space, 3), "After loading other copies");
            for (int leaving : new int[] {0, 1, 0}) {
                ServerPlayer rider = flight.crew.get(leaving);
                rider.stopRiding();
                rider.startRiding(arrived, true, false);
                expect(helper, flight.check(flight.space, 3), "Rider " + leaving + " returned");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void interruptedTransferRestoresOneShip(GameTestHelper helper) throws Exception {
        int site = 6;
        for (boolean committed : new boolean[] {false, true})
            try (Flight flight = new Flight(helper, site++)) {
                RocketEntity source = flight.rocket();
                FlightOwnership.Move move = FlightOwnership.begin(source, flight.earth);
                helper.assertTrue(move != null, "The transfer did not start");
                if (committed) {
                    move.commit(null, null);
                    flight.save();
                    source.enterSpaceFlight(flight.earth);
                }
                RocketEntity lost = flight.rocket();
                CompoundTag old = FlightOwnership.snapshot(lost);
                FlightOwnership restarted = new FlightOwnership(flight.server);
                helper.assertTrue(
                        restarted.record(flight.ship).state()
                                == (committed ? FlightRecord.State.COMMITTED : FlightRecord.State.PREPARED),
                        "Unexpected saved step");
                lost.ejectPassengers();
                lost.supersede();
                FlightOwnership.replace(restarted);
                ServerLevel expected = committed ? flight.space : flight.earth;
                RocketEntity stale = RocketRegistry.ROCKET.get().create(expected, EntitySpawnReason.LOAD);
                stale.load(TagIo.input(stale.registryAccess(), old));
                helper.assertTrue(!expected.addFreshEntity(stale), "An unsettled copy was accepted at startup");
                restarted.recover();
                RocketEntity restored = flight.rocket();
                helper.assertTrue(
                        flight.copies() == 1
                                && restored.level() == expected
                                && restored.propellant == 700
                                && restored.missionCargo.size() == 1
                                && restored.awaitingCrew.size() == 2,
                        "The ship was not restored once with its cargo and crew list");
                flight.save();
                helper.assertTrue(
                        flight.disk().state() == FlightRecord.State.STABLE
                                && flight.disk().epoch() == restored.seamless.epoch(),
                        "The restored ship did not settle");
            }
        helper.succeed();
    }

    private static Planet luna(MinecraftServer server) {
        return GalaxyData.get(server).planets.values().stream()
                .filter(planet -> GalaxyData.LUNA.equals(planet.location))
                .findFirst()
                .orElseThrow();
    }

    private static double fuel(RocketEntity rocket) {
        return RocketFuelRegistry.availablePoints(
                rocket.propellant, rocket.primaryFuelCarry, rocket.structure.fuel, rocket.primaryFluid);
    }

    private static boolean load(Flight flight, ServerLevel level) {
        long end = System.nanoTime() + 20_000_000_000L;
        flight.server.managedBlock(() -> {
            while (level.getChunkSource().pollTask()) {}
            level.entityManager.tick();
            return flight.index().approaches.loaded(flight.ship) || System.nanoTime() > end;
        });
        return flight.index().approaches.loaded(flight.ship);
    }

    private static void mark(RocketEntity rocket, ServerPlayer pilot, int planet, boolean set, double x, double z) {
        rocket.tickCount += LandingMark.REST;
        new LandingMark(rocket.getId(), planet, set, (int) Math.floor(x), (int) Math.floor(z)).apply(rocket, pilot);
    }

    private static void park(Flight flight, ItemStack chip) {
        RocketEntity rocket = flight.rocket();
        rocket.freeLaunch = rocket.guidedFlight = false;
        rocket.sync(RocketEntity.FLIGHT, 0);
        if (!rocket.setGuidanceChip(chip)) throw new IllegalStateException("chip refused");
    }

    private static ItemStack planetChip(Planet planet) {
        ItemStack chip = new ItemStack(OrbitalRegistry.PLANET_CHIP.get());
        PlanetIdChipItem.program(chip, planet);
        return chip;
    }

    private static ItemStack linker(ServerLevel level, BlockPos pos) {
        ItemStack linker =
                new ItemStack(ProcessingRegistry.PART_ITEMS.get("linker").get());
        LinkerItem.setTarget(
                linker, new LinkTarget(Optional.of(GlobalPos.of(level.dimension(), pos)), Optional.empty()));
        return linker;
    }

    @GameTest(template = "empty", batch = "flight_approach", timeoutTicks = 1200)
    public static void autopilotLandsWhereTheRouteSays(GameTestHelper helper) throws Exception {
        var guided = setting("GUIDED_SEAMLESS_FLIGHTS");
        var free = setting("EXPERIMENTAL_SPACE_FLIGHT");
        var fuel = setting("ROCKETS_REQUIRE_FUEL");
        boolean oldGuided = guided.get(), oldFuel = fuel.get();
        try {
            for (boolean linked : new boolean[] {false, true})
                try (Flight flight = new Flight(helper, linked ? 40 : 39)) {
                    guided.set(true);
                    fuel.set(false);
                    free.set(false);
                    Planet luna = luna(flight.server);
                    ServerLevel moon = PlanetRuntime.create(flight.server, luna);
                    ServerPlayer pilot = flight.crew.getFirst();
                    BlockPos site = new BlockPos(1200, 80, 1300);
                    park(flight, linked ? linker(moon, site) : planetChip(luna));
                    RocketEntity rocket = flight.rocket();
                    helper.assertTrue(rocket.launch(pilot) && rocket.guidedFlight, "The autopilot did not start");
                    CompoundTag saved = TagIo.save(rocket);
                    helper.assertTrue(
                            saved.getBooleanOr("guided_flight", false), "A restart during the climb loses the route");
                    double x = linked ? site.getX() + .5 : rocket.launchX,
                            z = linked ? site.getZ() + .5 : rocket.launchZ;
                    rocket.setPos(rocket.getX(), rocket.transferHeight, rocket.getZ());
                    LegacyFlight.tick(rocket, flight.earth);
                    expect(helper, flight.check(flight.space, 3), "Reaching space");
                    flight.save();
                    rocket = flight.rocket();
                    helper.assertTrue(
                            new SpaceNavigation.Route(GalaxyData.EARTH_ID, luna.id).equals(rocket.navigation.route()),
                            "The ship has no route");
                    rocket.orbitalControls(
                            pilot,
                            new OrbitalFlightControl(
                                    rocket.getId(), 1, new OrbitalMotion.Input(1, 0, 0, 0, 0, 0), true, true, true));
                    helper.assertTrue(
                            rocket.navigation.rcs
                                    && rocket.navigation.assist
                                    && rocket.orbitalInput.equals(OrbitalMotion.Input.NONE),
                            "The pilot steered against the autopilot");
                    int ticks = 0;
                    while (flight.rocket().level() == flight.space && ticks++ < 2000) {
                        rocket = flight.rocket();
                        if (rocket.navigation.target() != null
                                && rocket.navigation.target().gap() < 20
                                && ticks % 50 == 0) {
                            mark(rocket, pilot, luna.id, true, x + 300, z);
                            helper.assertTrue(rocket.navigation.landing == null, "The route could be changed");
                        }
                        LegacyFlight.tick(rocket, flight.space);
                        if (flight.index().approaches.active(flight.ship)
                                && !flight.index().approaches.loaded(flight.ship))
                            helper.assertTrue(load(flight, moon), "The ground was not loaded");
                    }
                    expect(helper, flight.check(moon, 2), "Arriving after " + ticks + " ticks");
                    rocket = flight.rocket();
                    helper.assertTrue(
                            rocket.getX() == x && rocket.getZ() == z,
                            "The ship arrived at " + rocket.position() + " instead of " + x + ", " + z);
                    helper.assertTrue(
                            rocket.structure.destination == GalaxyData.EARTH_ID
                                    && rocket.navigation == null
                                    && !rocket.guidedFlight,
                            "The ship did not keep its way back");
                    flight.save();
                }
        } finally {
            guided.set(oldGuided);
            fuel.set(oldFuel);
        }
        helper.succeed();
    }

    private static Station station(Flight flight, int x, int... pads) {
        Station station = new Station();
        station.deployed = true;
        station.orbitPlanet = GalaxyData.EARTH_ID;
        station.x = x;
        station.y = 130;
        station.z = 15100000;
        flight.space.getChunkAt(new BlockPos(x, 130, 15100000));
        for (int pad : pads) {
            BlockPos pos = new BlockPos(x + pad, 130, 15100000);
            flight.space.getChunkAt(pos);
            flight.space.setBlock(pos, OrbitalRegistry.LANDING_PAD.get().defaultBlockState(), 3);
            station.landingPads.put(pos.asLong(), "Pad " + pad);
        }
        GalaxyData.get(flight.server).newStation(station);
        return station;
    }

    private static ItemStack stationChip(Station station) {
        ItemStack chip = new ItemStack(OrbitalRegistry.STATION_CHIP.get());
        chip.set(ModComponents.STATION_LINK, new StationLink(station.id));
        return chip;
    }

    private static void climb(GameTestHelper helper, Flight flight, ServerLevel from) throws Exception {
        RocketEntity rocket = flight.rocket();
        helper.assertTrue(
                rocket.launch(flight.crew.getFirst()) && rocket.guidedFlight, "The station autopilot did not start");
        rocket.setPos(rocket.getX(), rocket.transferHeight, rocket.getZ());
        LegacyFlight.tick(rocket, from);
        expect(helper, flight.check(flight.space, 3), "Leaving for the station");
        flight.save();
        helper.assertTrue(flight.rocket().navigation.route() != null, "The ship has no route");
    }

    private static int cruise(GameTestHelper helper, Flight flight, ServerLevel to, int limit) {
        int ticks = 0;
        while (flight.rocket().flight() == 3 && ticks++ < limit) {
            LegacyFlight.tick(flight.rocket(), flight.space);
            if (flight.index().approaches.active(flight.ship)
                    && !flight.index().approaches.loaded(flight.ship))
                helper.assertTrue(load(flight, to), "The place was not loaded");
        }
        return ticks;
    }

    private static void descend(Flight flight, ServerLevel level) {
        RocketEntity rocket = flight.rocket();
        rocket.setPos(rocket.getX(), rocket.landingY, rocket.getZ());
        LegacyFlight.tick(rocket, level);
    }

    @GameTest(template = "empty", batch = "flight_approach", timeoutTicks = 1200)
    public static void autopilotVisitsStations(GameTestHelper helper) throws Exception {
        var docking = setting("STATION_SEAMLESS_FLIGHTS");
        var free = setting("EXPERIMENTAL_SPACE_FLIGHT");
        var fuel = setting("ROCKETS_REQUIRE_FUEL");
        var system = setting("TRAVEL_WITHIN_STAR_SYSTEM");
        boolean oldDocking = docking.get(), oldFuel = fuel.get(), oldSystem = system.get();
        try (Flight flight = new Flight(helper, 43)) {
            GalaxyData galaxy = GalaxyData.get(flight.server);
            Station station = station(flight, 15100000, 0, 40), other = station(flight, 15110000, 0);
            fuel.set(false);
            free.set(false);
            try {
                ServerPlayer pilot = flight.crew.getFirst();
                park(flight, stationChip(station));
                helper.assertTrue(
                        flight.rocket().launch(pilot) && !flight.rocket().guidedFlight,
                        "A station trip used the autopilot while it was off");
                docking.set(true);
                park(flight, planetChip(luna(flight.server)));
                helper.assertTrue(
                        flight.rocket().launch(pilot) && !flight.rocket().guidedFlight,
                        "The station setting changed a trip to a planet");
                park(flight, stationChip(station));
                BlockPos chosen = new BlockPos(station.x + 40, 130, station.z);
                helper.assertTrue(flight.rocket().selectLandingPad(chosen), "The pad could not be selected");
                climb(helper, flight, flight.earth);
                cruise(helper, flight, flight.space, 2000);
                expect(helper, flight.check(flight.space, 2), "Docking");
                RocketEntity rocket = flight.rocket();
                helper.assertTrue(
                        rocket.getX() == chosen.getX() + .5
                                && rocket.getZ() == chosen.getZ() + .5
                                && rocket.landingY == 131
                                && rocket.structure.destination == GalaxyData.EARTH_ID
                                && rocket.structure.stationId == station.id,
                        "The ship did not dock on the selected pad: " + rocket.position());
                flight.save();
                descend(flight, flight.space);
                helper.assertTrue(rocket.flight() == 0, "The ship did not land on the pad");
                park(flight, stationChip(other));
                system.set(false);
                helper.assertTrue(!rocket.launch(pilot), "The autopilot allowed a trip that the settings refuse");
                system.set(true);
                climb(helper, flight, flight.space);
                helper.assertTrue(
                        flight.rocket().navigation.route().home() == station.id
                                && flight.rocket().navigation.route().station() == other.id,
                        "The ship does not know its stations");
                cruise(helper, flight, flight.space, 2000);
                expect(helper, flight.check(flight.space, 2), "Docking at the second station");
                rocket = flight.rocket();
                helper.assertTrue(
                        rocket.getX() == other.x + .5 && rocket.structure.destination == GalaxyData.SPACE_ID,
                        "The ship did not reach the second station: " + rocket.position());
                flight.save();
                descend(flight, flight.space);
                park(flight, planetChip(galaxy.planets.get(GalaxyData.EARTH_ID)));
                double x = flight.rocket().getX(), z = flight.rocket().getZ();
                climb(helper, flight, flight.space);
                cruise(helper, flight, flight.earth, 2000);
                expect(helper, flight.check(flight.earth, 2), "Landing on Earth");
                rocket = flight.rocket();
                helper.assertTrue(
                        rocket.getX() == x && rocket.getZ() == z && rocket.structure.destination == GalaxyData.SPACE_ID,
                        "The ship landed at " + rocket.position());
                flight.save();
            } finally {
                galaxy.stations.remove(station.id);
                galaxy.stations.remove(other.id);
                galaxy.setDirty();
            }
        } finally {
            docking.set(oldDocking);
            fuel.set(oldFuel);
            system.set(oldSystem);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "flight_approach", timeoutTicks = 2400)
    public static void repeatedRestartsKeepEveryShip(GameTestHelper helper) throws Exception {
        try (Flight first = new Flight(helper, 54);
                Flight second = new Flight(helper, 55);
                Flight third = new Flight(helper, 56)) {
            List<Flight> flights = List.of(first, second, third);
            for (Flight flight : flights) {
                flight.rocket().enterSpaceFlight(flight.earth);
                flight.save();
                expect(helper, flight.check(flight.space, 3), "Reaching space");
                flight.rocket().navigation.velocity = new Vec3(flights.indexOf(flight), 2, 3);
            }
            long epoch = first.rocket().seamless.epoch();
            for (int restart = 0; restart < 25; restart++) {
                List<CompoundTag> saved = new ArrayList<>();
                List<BlockPos> places = new ArrayList<>();
                for (Flight flight : flights) {
                    RocketEntity rocket = flight.rocket();
                    saved.add(FlightOwnership.snapshot(rocket));
                    places.add(rocket.blockPosition());
                    rocket.ejectPassengers();
                    rocket.supersede();
                }
                FlightOwnership.replace(new FlightOwnership(first.server));
                first.index().recover();
                for (int index = 0; index < flights.size(); index++) {
                    Flight flight = flights.get(index);
                    RocketEntity rocket = RocketRegistry.ROCKET.get().create(flight.space, EntitySpawnReason.LOAD);
                    rocket.load(TagIo.input(rocket.registryAccess(), saved.get(index)));
                    helper.assertTrue(
                            flight.space.addFreshEntity(rocket) && rocket.awaitingCrew.size() == 2,
                            "Restart " + restart + " refused ship " + index);
                    helper.assertTrue(!rocket.holdForCrew(flight.space), "The crew did not return");
                    expect(helper, flight.check(flight.space, 3), "Restart " + restart + " ship " + index);
                    helper.assertTrue(
                            rocket.blockPosition().equals(places.get(index))
                                    && rocket.navigation.velocity.equals(new Vec3(index, 2, 3)),
                            "Restart " + restart + " moved ship " + index);
                }
                for (Flight flight : flights) flight.save();
            }
            helper.assertTrue(first.rocket().seamless.epoch() == epoch, "Restarts counted as transfers");
            helper.assertTrue(
                    FlightSlots.used(first.space, null) >= 3
                            && FlightDiagnostics.summary(first.server).contains("navigating="),
                    "The places in space were lost");
        }
        helper.succeed();
    }

    private static void restart(GameTestHelper helper, List<Flight> flights) throws Exception {
        List<CompoundTag> saved = new ArrayList<>();
        List<ServerLevel> levels = new ArrayList<>();
        for (Flight flight : flights) {
            RocketEntity rocket = flight.rocket();
            saved.add(FlightOwnership.snapshot(rocket));
            levels.add((ServerLevel) rocket.level());
            rocket.ejectPassengers();
            rocket.supersede();
        }
        FlightOwnership.replace(new FlightOwnership(flights.getFirst().server));
        flights.getFirst().index().recover();
        for (int index = 0; index < flights.size(); index++) {
            RocketEntity rocket = RocketRegistry.ROCKET.get().create(levels.get(index), EntitySpawnReason.LOAD);
            rocket.load(TagIo.input(rocket.registryAccess(), saved.get(index)));
            helper.assertTrue(levels.get(index).addFreshEntity(rocket), "The restart refused ship " + index);
            helper.assertTrue(!rocket.holdForCrew(levels.get(index)), "The crew of ship " + index + " did not return");
        }
    }
}
