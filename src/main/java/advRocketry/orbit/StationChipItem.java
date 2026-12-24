// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.orbit;

import advRocketry.AdvancedRocketryConfig;
import advRocketry.ModComponents;
import advRocketry.rocket.RocketBlockEntity;
import advRocketry.rocket.RocketPartBlock;
import advRocketry.space.GalaxyData;
import advRocketry.util.Texts;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** Programs a guidance computer with a specific deployed station. */
public final class StationChipItem extends Item {
    public StationChipItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {
        if (entity instanceof ServerPlayer player && player.tickCount % 20 == 0)
            StationRecovery.claim(GalaxyData.get(level.getServer()), StationLink.read(stack), player.getUUID());
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            TooltipDisplay display,
            Consumer<Component> tooltip,
            TooltipFlag flag) {
        long id = StationLink.read(stack);
        tooltip.accept(
                id > 0
                        ? Texts.translate("message.adv_rocketry.station_chip.station", id)
                        : Component.translatable("message.adv_rocketry.station_chip.unprogrammed"));
        if (id <= 0) tooltip.accept(Component.translatable("message.adv_rocketry.station_chip.how_to_link"));
        tooltip.accept(
                Component.translatable("message.adv_rocketry.station_chip.crouch_use_to_manage_return_destinations"));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        var chip = player.getItemInHand(hand);
        if (!player.isShiftKeyDown()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer serverPlayer) StationChipMenu.open(serverPlayer, hand);
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        if (context.getPlayer() != null && context.getPlayer().isShiftKeyDown()) {
            if (context.getPlayer() instanceof ServerPlayer player) StationChipMenu.open(player, context.getHand());
            return InteractionResult.SUCCESS;
        }
        return useOn(context);
    }

    private static InteractionResult linkAtPad(UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        GalaxyData galaxy = GalaxyData.get(level.getServer());
        Station station = StationLogic.at(galaxy, level, context.getClickedPos());
        Player player = context.getPlayer();
        if (station == null) {
            if (player != null)
                player.sendOverlayMessage(
                        Component.translatable("message.adv_rocketry.station_chip.pad_is_not_on_a_station"));
            return InteractionResult.FAIL;
        }
        context.getItemInHand().set(ModComponents.STATION_LINK, new StationLink(station.id));
        if (player != null) {
            StationRecovery.claim(galaxy, station.id, player.getUUID());
            player.sendOverlayMessage(Texts.translate("message.adv_rocketry.station_chip.linked", station.id));
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (StationLink.read(context.getItemInHand()) <= 0
                && context.getLevel().getBlockEntity(context.getClickedPos()) instanceof LandingPadBlockEntity)
            return linkAtPad(context);
        if (!(context.getLevel().getBlockEntity(context.getClickedPos()) instanceof RocketBlockEntity guidance)
                || guidance.kind() != RocketPartBlock.Kind.GUIDANCE) return InteractionResult.PASS;
        if (context.getLevel() instanceof ServerLevel level
                && !linkGuidance(
                        level,
                        guidance,
                        StationLink.read(context.getItemInHand()),
                        context.getPlayer(),
                        AdvancedRocketryConfig.travelWithinStarSystem())) return InteractionResult.FAIL;
        return InteractionResult.SUCCESS;
    }

    static boolean linkGuidance(
            ServerLevel level,
            RocketBlockEntity guidance,
            long stationId,
            @Nullable Player player,
            boolean withinStarSystem) {
        GalaxyData galaxy = GalaxyData.get(level.getServer());
        int source = StationLogic.orbitPlanet(galaxy, level, guidance.getBlockPos());
        if (StationLogic.target(galaxy, source, stationId, withinStarSystem) == null) {
            if (player != null)
                player.sendOverlayMessage(Component.translatable(
                        withinStarSystem
                                ? "message.adv_rocketry.rocket.the_target_station_is_not_available"
                                : "message.adv_rocketry.station_chip.this_station_is_not_deployed_in"));
            return false;
        }
        guidance.stationId = stationId;
        guidance.destination = GalaxyData.SPACE_ID;
        guidance.setChanged();
        level.sendBlockUpdated(guidance.getBlockPos(), guidance.getBlockState(), guidance.getBlockState(), 3);
        if (player != null)
            player.sendOverlayMessage(
                    Texts.translate("message.adv_rocketry.station_chip.guidance_set_to_station", stationId));
        return true;
    }
}
