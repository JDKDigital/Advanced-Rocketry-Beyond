// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.life;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.Main;
import advRocketry.ModTags;
import advRocketry.api.Hazard;
import advRocketry.orbit.ElevatorCapsule;
import advRocketry.orbit.StationLogic;
import advRocketry.processing.ProcessingFluids;
import advRocketry.rocket.RocketEntity;
import advRocketry.space.AdvancementLogic;
import advRocketry.space.GalaxyData;
import advRocketry.space.Milestone;
import advRocketry.space.Planet;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Original suit checks and vacuum cadence with a native, reversible gravity modifier. */
public final class PlanetEnvironment {
    private static final Identifier GRAVITY = Identifier.fromNamespaceAndPath(Main.MODID, "planet_gravity");
    private static final Identifier BIONIC_LEGS = Identifier.fromNamespaceAndPath(Main.MODID, "bionic_legs");

    private PlanetEnvironment() {}

    static boolean atmosphereBypass(Planet planet, EntityType<?> type) {
        var holder = BuiltInRegistries.ENTITY_TYPE.wrapAsHolder(type);
        if (holder.is(ModTags.ATMOSPHERE_IMMUNE)) return true;
        if (type == EntityType.PLAYER) return false;
        return planet.atmosphereImmune.stream().anyMatch(entry -> entry.matches(holder, Registries.ENTITY_TYPE));
    }

    public static void checkSpawn(MobSpawnEvent.PositionCheck event) {
        if (!AdvancedRocketryConfig.enableOxygen()
                || event.getSpawnType() != EntitySpawnReason.NATURAL
                        && event.getSpawnType() != EntitySpawnReason.CHUNK_GENERATION) return;
        var level = event.getLevel().getLevel();
        var mob = event.getEntity();
        var planet = GalaxyData.get(level.getServer()).planet(level);
        if (!planet.breathable()
                && !atmosphereBypass(planet, mob.getType())
                && !SealedRooms.breathable(level, mob.blockPosition()))
            event.setResult(MobSpawnEvent.PositionCheck.Result.FAIL);
    }

    private static boolean isExempt(LivingEntity living, Planet planet) {
        return living instanceof Player player && (player.isCreative() || player.isSpectator())
                || ProcessingFluids.isInLava(living)
                || living.isEyeInFluidType(NeoForgeMod.WATER_TYPE.value())
                || atmosphereBypass(planet, living.getType())
                || living.getVehicle() instanceof RocketEntity
                || living.getVehicle() instanceof ElevatorCapsule;
    }

    static EnumSet<Hazard> hazards(Planet planet) {
        if (planet.atmosphere <= 25) return EnumSet.of(Hazard.VACUUM);
        var hazards = EnumSet.noneOf(Hazard.class);
        if (!planet.oxygen || planet.atmosphere <= 75) hazards.add(Hazard.LOW_OXYGEN);
        if (planet.temperature > 450) hazards.add(planet.temperature >= 900 ? Hazard.SUPERHEATED : Hazard.HOT);
        if (planet.atmosphere > 200)
            hazards.add(planet.atmosphere > 800 ? Hazard.SUPER_HIGH_PRESSURE : Hazard.HIGH_PRESSURE);
        return hazards;
    }

    /** The hazards that reach the wearer; breathing uses up suit air. */
    private static EnumSet<Hazard> exposure(LivingEntity living, Level level, Planet planet) {
        var exposed = hazards(planet);
        Hazard breathing = exposed.contains(Hazard.VACUUM) ? Hazard.VACUUM : Hazard.LOW_OXYGEN;
        boolean airNeeded = exposed.contains(breathing);
        exposed.removeIf(hazard -> SuitAbilities.covered(living, hazard));
        var chest = living.getItemBySlot(EquipmentSlot.CHEST);
        boolean breathes = !airNeeded || !exposed.contains(breathing) && SuitAbilities.consumeAir(level, chest);
        if (!breathes) exposed.add(breathing);
        return exposed;
    }

    private static int cadence(Planet planet) {
        return planet.atmosphere <= 25 || !planet.oxygen ? 10 : 20;
    }

    public static void tickLiving(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity living)
                || living instanceof ServerPlayer
                || !(living.level() instanceof ServerLevel level)
                || level.getGameTime() % 10 != 0
                || !AdvancedRocketryConfig.enableOxygen()) return;
        var planet = GalaxyData.get(level.getServer()).planet(level);
        if (level.getGameTime() % cadence(planet) == 0 && !isExempt(living, planet))
            applyAtmosphere(living, level, planet);
    }

    private static void applyAtmosphere(LivingEntity living, ServerLevel level, Planet planet) {
        if (planet.breathable() || SealedRooms.breathable(level, SealedRooms.breathingPosition(living))) {
            var chest = living.getItemBySlot(EquipmentSlot.CHEST);
            int refill = SuitAbilities.airSupply(chest).refill();
            if (refill > 0 && level.getGameTime() % 20 == 0) SpaceBreathing.fill(level, chest, refill);
            return;
        }
        var exposed = exposure(living, level, planet);
        if (exposed.isEmpty()) return;
        boolean vacuum = exposed.contains(Hazard.VACUUM);
        boolean breathless = exposed.contains(Hazard.LOW_OXYGEN);
        boolean noOxygen = breathless && !planet.oxygen;
        boolean superheated = exposed.contains(Hazard.SUPERHEATED);
        boolean hot = superheated || exposed.contains(Hazard.HOT);
        boolean superHighPressure = exposed.contains(Hazard.SUPER_HIGH_PRESSURE);
        int heatDamage = superheated ? 4 : hot ? 1 : 0;
        // Without oxygen, heat hurts through the fire damage below.
        int otherDamage = Math.max(planet.oxygen ? heatDamage : 0, superHighPressure ? 1 : 0);
        int damage = vacuum ? AdvancedRocketryConfig.vacuumDamage() : breathless ? 1 : otherDamage;
        if ((damage > 0 || hot) && living instanceof ServerPlayer player) AtmosphereSync.warn(player);
        if (damage > 0) living.hurtServer(level, living.damageSources().drown(), damage);
        if (hot && !planet.oxygen && level.getGameTime() % 20 == 0)
            living.hurtServer(level, living.damageSources().onFire(), heatDamage);
        if (hot && planet.oxygen) living.setRemainingFireTicks(20);
        int slowdown = vacuum || noOxygen ? 4 : hot || superHighPressure ? 3 : 2;
        living.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, slowdown));
        if (!hot || noOxygen) living.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, 40, slowdown));
        if ((vacuum || noOxygen) && AdvancedRocketryConfig.atmosphericNausea())
            living.addEffect(
                    new MobEffectInstance(MobEffects.NAUSEA, 400, noOxygen && planet.atmosphere > 200 ? 2 : 1));
    }

    public static void breatheUnderwater(LivingBreatheEvent event) {
        LivingEntity living = event.getEntity();
        if (event.canBreathe()
                || !(living.level() instanceof ServerLevel level)
                || !living.isEyeInFluidType(NeoForgeMod.WATER_TYPE.value())
                || !SuitAbilities.covered(living, Hazard.LOW_OXYGEN)) return;
        var chest = living.getItemBySlot(EquipmentSlot.CHEST);
        boolean consume = level.getGameTime() % 20 == 0;
        if (consume ? SuitAbilities.consumeAir(level, chest) : SuitAbilities.hasAir(level, chest))
            event.setCanBreathe(true);
    }

    public static void preventNarcosisJump(LivingEvent.LivingJumpEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !AdvancedRocketryConfig.enableOxygen()) return;
        var level = player.level();
        var planet = GalaxyData.get(player.level().getServer()).planet(level);
        if (isExempt(player, planet)
                || planet.oxygen
                || planet.atmosphere <= 800
                || SealedRooms.breathable(level, SealedRooms.breathingPosition(player))) return;
        var chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (SuitAbilities.covered(player, Hazard.LOW_OXYGEN)
                && SuitAbilities.covered(player, Hazard.SUPER_HIGH_PRESSURE)
                && SuitAbilities.hasAir(level, chest)) return;
        var motion = player.getDeltaMovement();
        player.setDeltaMovement(motion.x, 0, motion.z);
        player.hurtMarked = true;
    }

    public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        AtmosphereSync.tick(player);
        JetpackControl.tick(player);
        var galaxy = GalaxyData.get(player.level().getServer());
        var planet = galaxy.planet(player.level());
        if (GalaxyData.LUNA.equals(planet.location)
                && player.level().getGameTime() % 20 == 0
                && player.blockPosition().distSqr(new BlockPos(2347, 80, 67)) < 512)
            AdvancementLogic.grant(player, Milestone.APOLLO_SITE);
        if (!planet.breathable()
                && player.level().getGameTime() % 20 == 0
                && SealedRooms.breathable(player.level(), SealedRooms.breathingPosition(player)))
            AdvancementLogic.grant(player, Milestone.SEALED_ROOM);
        var gravity = player.getAttribute(Attributes.GRAVITY);
        if (gravity != null) {
            double localGravity = planet.gravity;
            if (planet.id == GalaxyData.SPACE_ID) {
                var station = StationLogic.at(galaxy, player.level(), player.blockPosition());
                localGravity = station != null && station.gravity != null ? station.gravity : 0;
            }
            double amount = localGravity - 1;
            var modifier = gravity.getModifier(GRAVITY);
            if (modifier != null && modifier.amount() != amount) gravity.removeModifier(GRAVITY);
            if (amount != 0 && gravity.getModifier(GRAVITY) == null)
                gravity.addTransientModifier(
                        new AttributeModifier(GRAVITY, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            if (localGravity <= 0) player.fallDistance = 0;
        }
        var legArmor = player.getItemBySlot(EquipmentSlot.LEGS);
        int legUpgrades =
                legArmor.getItem() instanceof SpaceSuitItem suit ? suit.countModule(legArmor, "legs_upgrade") : 0;
        var movement = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (movement != null) {
            var old = movement.getModifier(BIONIC_LEGS);
            double boost = player.isSprinting() ? Math.min(legUpgrades, 4) : 0;
            if (old != null && old.amount() != boost) movement.removeModifier(BIONIC_LEGS);
            if (boost > 0 && movement.getModifier(BIONIC_LEGS) == null)
                movement.addTransientModifier(
                        new AttributeModifier(BIONIC_LEGS, boost, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        var bootArmor = player.getItemBySlot(EquipmentSlot.FEET);
        if (bootArmor.getItem() instanceof SpaceSuitItem boots
                && boots.countModule(bootArmor, "padded_boots_upgrade") > 0
                && (!AdvancedRocketryConfig.lowGravityBoots() || planet.gravity < 1)) player.fallDistance = 0;
        if (!AdvancedRocketryConfig.enableOxygen() || isExempt(player, planet)) return;
        Frostbite.tick(player, player.level(), planet);
        if (player.level().getGameTime() % cadence(planet) == 0) applyAtmosphere(player, player.level(), planet);
    }
}
