// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.orbit;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.multiblock.FormedMachineParts;
import advRocketry.util.ModMenu;
import advRocketry.util.SplitIntData;
import java.util.function.IntUnaryOperator;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.items.ItemHandlerCopySlot;
import net.neoforged.neoforge.items.SlotItemHandler;

public final class OrbitalMenu extends ModMenu {
    private static final int COUNT = 42;
    public static final int ARTIFACT_WINDOW = 7;
    public final OrbitalBlockEntity entity;
    private final SplitIntData data;
    private final Level level;
    private final int machineSlots;
    private final boolean artifactStrip;
    public final int inventoryTop;
    private int artifactOffset;

    public OrbitalMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(id, inventory, readOpening(inventory, buffer), SplitIntData.client(COUNT));
    }

    private static OrbitalBlockEntity readOpening(Inventory inventory, RegistryFriendlyByteBuf buffer) {
        var pos = buffer.readBlockPos();
        var state = Block.stateById(buffer.readVarInt());
        var existing = inventory.player.level().getBlockEntity(pos);
        var entity = existing instanceof OrbitalBlockEntity orbital
                        && orbital.getBlockState().equals(state)
                ? orbital
                : new OrbitalBlockEntity(pos, state);
        entity.observation.seed = buffer.readLong();
        entity.dockingId = buffer.readUtf(32);
        entity.dockingTarget = buffer.readUtf(32);
        return entity;
    }

    public static void writeOpeningData(RegistryFriendlyByteBuf buffer, OrbitalBlockEntity entity) {
        buffer.writeBlockPos(entity.getBlockPos());
        buffer.writeVarInt(Block.getId(entity.getBlockState()));
        buffer.writeLong(entity.observation.seed);
        buffer.writeUtf(entity.dockingId, 32);
        buffer.writeUtf(entity.dockingTarget, 32);
    }

    public String horizonBonus() {
        return HorizonModules.displayPercent(Float.intBitsToFloat(data.value(39)));
    }

    public long asteroidSeed() {
        var current = level.getBlockEntity(entity.getBlockPos());
        return current instanceof OrbitalBlockEntity orbital ? orbital.observation.seed : entity.observation.seed;
    }

    public OrbitalMenu(int id, Inventory inventory, OrbitalBlockEntity entity) {
        this(id, inventory, entity, SplitIntData.server(COUNT, snapshot(entity)));
    }

    private static IntUnaryOperator snapshot(OrbitalBlockEntity entity) {
        int[] values = new int[COUNT];
        long[] sampled = {Long.MIN_VALUE};
        return index -> {
            long time = entity.getLevel() == null ? 0 : entity.getLevel().getGameTime();
            if (sampled[0] != time) {
                sampled[0] = time;
                for (int i = 0; i < COUNT; i++) values[i] = value(entity, i);
            }
            return values[index];
        };
    }

    private static int value(OrbitalBlockEntity entity, int index) {
        return switch (index) {
            case 0 -> entity.energy.getEnergyStored();
            case 1 ->
                entity.stationGravityController() ? StationMotionLogic.targetGravity(entity) : entity.warpDestination;
            case 2 -> entity.stationGravityController() ? StationMotionLogic.currentGravity(entity) : 100;
            case 3 -> entity.observation.ticks;
            case 4 -> entity.observation.candidate;
            case 5 -> entity.areaGravity;
            case 6 -> entity.areaRadius;
            case 7 -> entity.areaDirection;
            case 8 -> entity.laser.x;
            case 9 -> entity.laser.z;
            case 10 -> entity.laser.running ? 1 : 0;
            case 11 -> entity.laser.jammed ? 1 : 0;
            case 12 -> entity.laser.terrain ? 1 : 0;
            case 13 -> entity.biomeScanner() ? BiomeScannerLogic.scannedPlanet(entity) : -3;
            case 14 -> entity.beaconEnabled ? 1 : 0;
            case 15 -> entity.railgunMinimum;
            case 16 -> entity.railgunRedstone;
            case 17 -> entity.researchChannels;
            case 18 -> entity.discoveryTicks;
            case 19 ->
                entity.atmosphereTerraformer()
                        ? (int) (entity.terraformingTicks * 1000L / AdvancedRocketryConfig.terraformDuration())
                        : 0;
            case 20 -> entity.terraformingDirection;
            case 21 -> entity.stationAltitudeController() ? StationMotionLogic.altitude(entity) : 4;
            case 22 -> entity.stationAltitudeController() ? StationMotionLogic.targetAltitude(entity) : 4;
            case 23, 24, 25 ->
                entity.stationOrientationController() ? StationMotionLogic.targetRotation(entity, index - 23) : 0;
            case 27 -> entity.hologram.target;
            case 28 -> entity.hologram.star;
            case 29 -> entity.hologram.center;
            case 30 -> entity.hologram.size;
            case 31 -> entity.hologram.redstone;
            case 32 -> entity.warpCore() ? WarpCoreLogic.stationFuel(entity) : 0;
            case 33 -> entity.warpCore() && WarpCoreLogic.complete(entity) ? 1 : 0;
            case 34 -> entity.builderProgress;
            case 35 -> entity.observation.options.length;
            case 36 -> entity.observation.optionIndex;
            case 37 -> entity.observatory() ? ObservatoryLogic.researchData(entity, ResearchType.COMPOSITION) : 0;
            case 38 -> entity.observatory() ? ObservatoryLogic.researchData(entity, ResearchType.MASS) : 0;
            case 39 -> Float.floatToIntBits(entity.horizonModules.bonusPercent());
            case 40 -> entity.observatory() ? entity.artifactsInUse() : 0;
            case 41 -> entity.terraformingEnabled ? 1 : 0;
            default -> 0;
        };
    }

    private static int inventoryTop(OrbitalBlockEntity entity, boolean artifactStrip) {
        if (entity.hatch()) return 67;
        if (entity.solarArray()) return 60;
        if (entity.microwaveReceiver() || entity.blackHoleGenerator()) return 90;
        if (entity.stationGravityController()
                || entity.stationAltitudeController()
                || entity.beacon()
                || entity.warpCore()) return 72;
        if (entity.areaGravityController()) return 79;
        if (entity.spaceElevator()) return 91;
        if (entity.dockingPort()) return 101;
        if (entity.astrobodyProcessor() || entity.atmosphereTerraformer() || entity.terminal()) return 110;
        if (entity.selectorControls()) return 111;
        if (entity.railgun()) return 130;
        if (entity.stationOrientationController()) return 131;
        if (entity.orbitalLaser()) return 132;
        if (entity.builder() || entity.warpController()) return 145;
        if (entity.biomeScanner()) return 146;
        if (entity.observatory()) return artifactStrip ? 143 : 111;
        return 105;
    }

    private OrbitalMenu(int id, Inventory inventory, OrbitalBlockEntity entity, SplitIntData data) {
        super(OrbitalRegistry.MENU.get(), id);
        this.entity = entity;
        this.level = inventory.player.level();
        this.data = data;
        if (entity.hatch()
                || entity.microwaveReceiver()
                || entity.blackHoleGenerator()
                || entity.railgun()
                || entity.astrobodyProcessor()
                || entity.atmosphereTerraformer()) addSlot(new SlotItemHandler(entity.inventory, 0, 13, 29));
        else if (entity.terminal()) {
            addSlot(new SlotItemHandler(entity.inventory, 0, 13, 29));
            addSlot(new SlotItemHandler(entity.inventory, 1, 95, 29));
        } else if (entity.observatory()) {
            for (int slot = 0; slot <= 5; slot++)
                addSlot(new SlotItemHandler(entity.inventory, slot, 14 + slot * 27, 36));
            if (AsteroidCatalog.usesArtifacts(level.registryAccess()))
                for (int window = 0; window < ARTIFACT_WINDOW; window++)
                    addSlot(new ArtifactSlot(this, window, 8 + window * 18, 110));
        } else if (entity.warpController()) {
            for (int slot = 0; slot <= 8; slot++)
                addSlot(new SlotItemHandler(entity.inventory, slot, 8 + slot * 18, 91));
        } else if (entity.builder()) {
            addSlot(new ItemHandlerCopySlot(entity.inventory, 0, 36, 36));
            for (int slot = 1; slot <= 6; slot++)
                addSlot(new ItemHandlerCopySlot(entity.inventory, slot, 42 + slot * 18, 36));
            addSlot(new SlotItemHandler(entity.inventory, 7, 9, 36));
            addSlot(new SlotItemHandler(entity.inventory, 8, 9, 68));
            addSlot(new SlotItemHandler(entity.inventory, 9, 150, 68));
            addSlot(new SlotItemHandler(entity.inventory, 11, 60, 68));
        }
        machineSlots = slots.size();
        artifactStrip = entity.observatory() && AsteroidCatalog.usesArtifacts(level.registryAccess());
        inventoryTop = inventoryTop(entity, artifactStrip);
        addPlayerInventory(inventory, 8, inventoryTop);
        addDataSlots(data);
    }

    public int energy() {
        return data.value(0);
    }

    public boolean artifactStrip() {
        return artifactStrip;
    }

    public int artifactsInUse() {
        return data.value(40);
    }

    public int artifactOffset() {
        return artifactOffset;
    }

    private int shownArtifactSlots() {
        return Math.min(OrbitalBlockEntity.ARTIFACT_SLOTS, artifactsInUse() + 1);
    }

    public int visibleArtifactSlots() {
        return Math.clamp(shownArtifactSlots() - artifactOffset, 0, ARTIFACT_WINDOW);
    }

    public boolean artifactsScroll() {
        return shownArtifactSlots() > ARTIFACT_WINDOW;
    }

    public void scrollArtifacts(int delta) {
        artifactOffset = Math.clamp(artifactOffset + delta, 0, Math.max(0, shownArtifactSlots() - ARTIFACT_WINDOW));
    }

    public int warpDestination() {
        return data.value(1);
    }

    public int hologramTarget() {
        return data.value(27);
    }

    public int hologramStar() {
        return data.value(28);
    }

    public int hologramCenter() {
        return data.value(29);
    }

    public int hologramSize() {
        return data.value(30);
    }

    public int hologramRedstone() {
        return data.value(31);
    }

    public int stationFuel() {
        return data.value(32);
    }

    public boolean warpCoreFormed() {
        return data.value(33) != 0;
    }

    public int builderProgress() {
        return data.value(34);
    }

    public int asteroidOptions() {
        return data.value(35);
    }

    public int asteroidOptionIndex() {
        return data.value(36);
    }

    public int compositionData() {
        return data.value(37);
    }

    public int massData() {
        return data.value(38);
    }

    public int discoveryTicks() {
        return data.value(18);
    }

    public int terraformingTicks() {
        return data.value(19);
    }

    public int terraformingDirection() {
        return data.value(20);
    }

    public boolean terraformingEnabled() {
        return data.value(41) != 0;
    }

    public int stationAltitude() {
        return data.value(21);
    }

    public int stationTargetAltitude() {
        return data.value(22);
    }

    public int targetRotation(int axis) {
        return data.value(23 + axis);
    }

    public int stationTargetGravity() {
        return data.value(1);
    }

    public int stationCurrentGravity() {
        return data.value(2);
    }

    public int observationTicks() {
        return data.value(3);
    }

    public int asteroidCandidate() {
        return data.value(4);
    }

    public int areaGravity() {
        return data.value(5);
    }

    public int areaRadius() {
        return data.value(6);
    }

    public int areaDirection() {
        return data.value(7);
    }

    public int laserX() {
        return data.value(8);
    }

    public int laserZ() {
        return data.value(9);
    }

    public boolean laserRunning() {
        return data.value(10) != 0;
    }

    public boolean laserJammed() {
        return data.value(11) != 0;
    }

    public boolean laserTerrain() {
        return data.value(12) != 0;
    }

    public int scannedPlanet() {
        return data.value(13);
    }

    public boolean beaconEnabled() {
        return data.value(14) != 0;
    }

    public int railgunMinimum() {
        return data.value(15);
    }

    public int railgunRedstone() {
        return data.value(16);
    }

    public int researchChannels() {
        return data.value(17);
    }

    @Override
    public boolean stillValid(Player player) {
        return !entity.isRemoved() && FormedMachineParts.withinMenuRange(player, entity.getBlockPos());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), copy = stack.copy();
        if (index < machineSlots) {
            if (!moveItemStackTo(stack, machineSlots, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            boolean moved = false;
            for (int target = 0; target < machineSlots; target++)
                if (slots.get(target).mayPlace(stack) && moveItemStackTo(stack, target, target + 1, false)) {
                    moved = true;
                    break;
                }
            if (!moved) return ItemStack.EMPTY;
        }
        slot.set(stack.isEmpty() ? ItemStack.EMPTY : stack);
        return copy;
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (!stillValid(player) || player.level().isClientSide()) return false;
        if (button >= WarpLogic.SELECT_DESTINATION && entity.warpController()) {
            WarpLogic.selectDestination(entity, button - WarpLogic.SELECT_DESTINATION);
            return true;
        }
        if (button == OrbitalAction.ARTIFACTS_BACK.id() && artifactStrip) {
            scrollArtifacts(-1);
            return true;
        }
        if (button == OrbitalAction.ARTIFACTS_FORWARD.id() && artifactStrip) {
            scrollArtifacts(1);
            return true;
        }
        if (button == OrbitalAction.BUILD.id() && entity.builder()) SatelliteBuilderLogic.build(entity);
        else if (button == OrbitalAction.TRANSFER_DATA.id() && entity.terminal())
            SatelliteTerminalLogic.transferData(entity);
        else if (button == OrbitalAction.WARP.id() && entity.warpController()) WarpLogic.warp(entity);
        else if (button == OrbitalAction.GRAVITY_DOWN.id() && entity.stationGravityController())
            StationMotionLogic.adjustGravity(entity, -10);
        else if (button == OrbitalAction.GRAVITY_UP.id() && entity.stationGravityController())
            StationMotionLogic.adjustGravity(entity, 10);
        else if (button == OrbitalAction.OBSERVE.id() && entity.observatory()) entity.startObservation();
        else if (button == OrbitalAction.PROGRAM_ASTEROID.id() && entity.observatory()) entity.programAsteroidChip();
        else if (button == OrbitalAction.TRAVEL.id()
                && entity.spaceElevator()
                && player instanceof ServerPlayer passenger) {
            if (SpaceElevatorLogic.travel(entity, passenger)) passenger.closeContainer();
        } else if (button >= OrbitalAction.AREA_GRAVITY_DOWN.id()
                && button <= OrbitalAction.AREA_DIRECTION.id()
                && entity.areaGravityController()) AreaGravityLogic.adjust(entity, button);
        else if ((button >= OrbitalAction.LASER_TOGGLE.id() && button <= OrbitalAction.LASER_CLEAR_JAM.id())
                && entity.orbitalLaser()) OrbitalLaserLogic.control(entity, button);
        else if (button == OrbitalAction.BEACON_TOGGLE.id() && entity.beacon()) entity.toggleBeacon();
        else if (button >= OrbitalAction.RAILGUN_MINIMUM_DOWN.id()
                && button <= OrbitalAction.RAILGUN_REDSTONE.id()
                && entity.railgun()) RailgunLogic.control(entity, button);
        else if (button >= OrbitalAction.RESEARCH_COMPOSITION.id()
                && button <= OrbitalAction.RESEARCH_MASS.id()
                && entity.astrobodyProcessor()) AstrobodyProcessorLogic.control(entity, button);
        else if (button == OrbitalAction.DISCOVER.id() && entity.warpController()) PlanetDiscoveryLogic.start(entity);
        else if (button == OrbitalAction.IMPORT_PLANET.id() && entity.warpController())
            PlanetDiscoveryLogic.importChip(entity);
        else if (button >= OrbitalAction.TERRAFORM_INCREASE.id()
                && button <= OrbitalAction.TERRAFORM_TOGGLE.id()
                && entity.atmosphereTerraformer()) TerraformerLogic.control(entity, button);
        else if (button == OrbitalAction.ALTITUDE_DOWN.id() && entity.stationAltitudeController())
            StationMotionLogic.adjustAltitude(entity, -10);
        else if (button == OrbitalAction.ALTITUDE_UP.id() && entity.stationAltitudeController())
            StationMotionLogic.adjustAltitude(entity, 10);
        else if (button >= OrbitalAction.ROTATION_X_DOWN.id()
                && button <= OrbitalAction.ROTATION_Z_UP.id()
                && entity.stationOrientationController())
            StationMotionLogic.adjustRotation(
                    entity, (button - OrbitalAction.ROTATION_X_DOWN.id()) / 2, button % 2 == 0 ? -10 : 10);
        else if (button == OrbitalAction.ROTATION_RESET.id() && entity.stationOrientationController())
            StationMotionLogic.resetRotation(entity);
        else if (button >= OrbitalAction.SELECTOR_NEXT.id()
                && button <= OrbitalAction.SELECTOR_REDSTONE.id()
                && entity.selectorControls()) HolographicSelectorLogic.control(entity, button);
        else if (button == OrbitalAction.COPY_CHIP.id() && entity.builder()) SatelliteBuilderLogic.copyChip(entity);
        else if (button == OrbitalAction.NEXT_ASTEROID.id() && entity.observatory())
            ObservatoryLogic.selectNext(entity);
        else return false;
        player.sendSystemMessage(entity.status);
        return true;
    }
}
