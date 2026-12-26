package advRocketry.life;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.ModComponents;
import advRocketry.orbit.BeaconFinderItem;
import advRocketry.orbit.BeaconLogic;
import advRocketry.processing.ProcessingFluids;
import advRocketry.space.GalaxyData;
import advRocketry.space.Planet;
import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import advRocketry.testing.TestPlayers;
import advRocketry.testing.TestSuits;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

@GameTestHolder("adv_rocketry")
public final class SuitAbilityTests {
    /** A connected survival player on a planet whose air the test controls. */
    private static final class Wearer implements AutoCloseable {
        final ServerLevel level;
        final ServerPlayer player;
        final TestPlayers.Visitor visitor;
        final Planet planet;
        final int pressure, temperature;
        final boolean oxygen;
        final long time;

        Wearer(GameTestHelper helper) {
            level = helper.getLevel();
            var server = level.getServer();
            planet = GalaxyData.get(server).planet(level);
            pressure = planet.atmosphere;
            temperature = planet.temperature;
            oxygen = planet.oxygen;
            time = level.getGameTime();
            visitor = TestPlayers.join(server, level, "suit-test");
            player = visitor.player();
            player.setGameMode(GameType.CREATIVE);
            for (int tick = 0; tick < 61; tick++) player.tick();
            player.setGameMode(GameType.SURVIVAL);
            var pos = helper.absolutePos(new BlockPos(3, 3, 3)).atY(240);
            player.setPos(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
        }

        ItemStack vacuumSet(int air) {
            var chest = TestSuits.piece("vacuum_chest");
            chest.set(ModComponents.SEALED_AIR, air);
            player.setItemSlot(EquipmentSlot.HEAD, TestSuits.piece("vacuum_helmet"));
            player.setItemSlot(EquipmentSlot.CHEST, chest);
            player.setItemSlot(EquipmentSlot.LEGS, TestSuits.piece("vacuum_legs"));
            player.setItemSlot(EquipmentSlot.FEET, TestSuits.piece("vacuum_boots"));
            return chest;
        }

        float damage(int pressure, int temperature, boolean oxygen, int tick) {
            planet.atmosphere = pressure;
            planet.temperature = temperature;
            planet.oxygen = oxygen;
            data().setGameTime(time + Math.floorMod(-time, 20) + tick);
            player.removeAllEffects();
            player.setHealth(20);
            player.invulnerableTime = 0;
            player.clearFire();
            PlanetEnvironment.tick(new PlayerTickEvent.Post(player));
            return 20 - player.getHealth();
        }

        boolean receivesBeacons() {
            var channel = visitor.channel();
            channel.outboundMessages().clear();
            BeaconLogic.sendFinders(level.getServer());
            channel.flushOutbound();
            return channel.outboundMessages().stream()
                    .anyMatch(message -> message instanceof ClientboundCustomPayloadPacket packet
                            && packet.payload() instanceof BeaconFinderItem.Payload);
        }

        private ServerLevelData data() {
            return (ServerLevelData) level.getServer().overworld().getLevelData();
        }

        @Override
        public void close() {
            planet.atmosphere = pressure;
            planet.temperature = temperature;
            planet.oxygen = oxygen;
            data().setGameTime(time);
            visitor.close();
        }
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void onlyUncoveredHazardsHurt(GameTestHelper helper) {
        try (var wearer = new Wearer(helper)) {
            var chest = wearer.vacuumSet(50);
            helper.assertTrue(
                    wearer.damage(0, 100, true, 0) == 0 && SpaceBreathing.air(wearer.level, chest) == 49,
                    "A vacuum suit did not protect from vacuum or did not use its air");
            helper.assertTrue(
                    wearer.damage(50, 100, true, 0) == 0 && SpaceBreathing.air(wearer.level, chest) == 48,
                    "A vacuum suit did not cover thin air as the weaker hazard");
            helper.assertTrue(
                    wearer.damage(100, 451, true, 0) == 1 && SpaceBreathing.air(wearer.level, chest) == 48,
                    "A vacuum suit protected from heat or used air where the planet has it");
            helper.assertTrue(wearer.damage(801, 100, true, 0) == 1, "A vacuum suit protected from pressure");
            helper.assertTrue(
                    wearer.damage(100, 900, false, 0) == 4 && wearer.damage(100, 900, false, 10) == 0,
                    "Supplying air made heat hurt more than wearing no suit");
            chest.set(ModComponents.SEALED_AIR, 0);
            helper.assertTrue(
                    wearer.damage(0, 100, true, 0) == AdvancedRocketryConfig.vacuumDamage(),
                    "An empty suit protected from vacuum");
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void everyPieceMustCoverTheHazard(GameTestHelper helper) {
        try (var wearer = new Wearer(helper)) {
            var chest = wearer.vacuumSet(50);
            wearer.player.setItemSlot(EquipmentSlot.FEET, TestSuits.piece("heat_boots"));
            helper.assertTrue(
                    wearer.damage(0, 100, true, 0) == AdvancedRocketryConfig.vacuumDamage()
                            && SpaceBreathing.air(wearer.level, chest) == 50,
                    "A set with one uncovered piece protected from vacuum or used air");
            helper.assertTrue(wearer.damage(50, 100, true, 0) == 0, "Boots mattered for breathing thin air");
            helper.assertTrue(wearer.damage(100, 451, true, 0) == 1, "Heat boots alone protected from heat");
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void declaredAirRefillsOnlyInBreathableAir(GameTestHelper helper) {
        try (var wearer = new Wearer(helper)) {
            var chest = wearer.vacuumSet(93);
            wearer.damage(100, 286, true, 0);
            helper.assertTrue(SpaceBreathing.air(wearer.level, chest) == 98, "Air did not refill in breathable air");
            wearer.damage(100, 286, true, 0);
            helper.assertTrue(SpaceBreathing.air(wearer.level, chest) == 100, "Refilling passed the capacity");
            wearer.damage(0, 100, true, 0);
            helper.assertTrue(SpaceBreathing.air(wearer.level, chest) == 99, "Air refilled in a vacuum");
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void chargerFillsDeclaredAirToItsCapacity(GameTestHelper helper) {
        try (var wearer = new Wearer(helper)) {
            var chest = wearer.vacuumSet(40);
            var pos = helper.absolutePos(new BlockPos(3, 2, 3));
            wearer.level.setBlock(pos, LifeSupportRegistry.CHARGER.get().defaultBlockState(), 2);
            wearer.player.setPos(pos.getX() + .5, pos.getY() + 1, pos.getZ() + .5);
            if (!(wearer.level.getBlockEntity(pos) instanceof OxygenBlockEntity charger)) {
                helper.fail("The oxygen charger has no block entity");
                return;
            }
            var oxygen = ProcessingFluids.DEFINITIONS.get("oxygen").source.get();
            charger.tank.fill(new FluidStack(oxygen, 1000), IFluidHandler.FluidAction.EXECUTE);
            charger.tick();
            helper.assertTrue(
                    SpaceBreathing.air(wearer.level, chest) == 100 && charger.tank.getFluidAmount() == 940,
                    "The charger did not fill the declared air supply to its capacity");
            var enchantments = wearer.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
            chest.enchant(enchantments.getOrThrow(SpaceBreathing.KEY), 1);
            helper.assertTrue(
                    SpaceBreathing.capacity(wearer.level, chest)
                            == Math.max(100, AdvancedRocketryConfig.sealedArmorAirCapacity()),
                    "An airtight chest with its own air supply did not use the larger capacity");
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void helmetDisplayAnswersPerStack(GameTestHelper helper) {
        try (var wearer = new Wearer(helper)) {
            var plain = TestSuits.piece("vacuum_helmet");
            wearer.player.setItemSlot(EquipmentSlot.HEAD, plain);
            helper.assertTrue(
                    SuitAbilities.showsAtmosphere(plain)
                            && !SuitAbilities.showsBeacons(plain)
                            && !wearer.receivesBeacons(),
                    "A helmet without its own answer did not use the data map");
            var upgraded = TestSuits.piece("vacuum_helmet");
            upgraded.set(DataComponents.CUSTOM_NAME, Component.literal("Upgraded"));
            wearer.player.setItemSlot(EquipmentSlot.HEAD, upgraded);
            helper.assertTrue(
                    SuitAbilities.showsBeacons(upgraded) && wearer.receivesBeacons(),
                    "A helmet that shows beacons did not receive them");
        }
        helper.succeed();
    }
}
