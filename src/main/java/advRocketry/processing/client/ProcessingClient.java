// SPDX-License-Identifier: MIT
// Copyright (c) 2026 Saymayhem LLC. See NOTICE.md for original source notices.

package advRocketry.processing.client;

import advRocketry.Main;
import advRocketry.api.RegisterMachineRenderersEvent;
import advRocketry.processing.MachinePorts;
import advRocketry.processing.ProcessingFluids;
import advRocketry.processing.ProcessingRegistry;
import com.mojang.serialization.MapCodec;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModLoader;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterFluidModelsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.fluid.FluidTintSource;
import org.jspecify.annotations.Nullable;

public final class ProcessingClient {
    public static final Identifier PART_COLOR = Identifier.fromNamespaceAndPath(Main.MODID, "part_color");
    private static Map<Item, Integer> partColors;

    private ProcessingClient() {}

    public record PartTint() implements ItemTintSource {
        public static final MapCodec<PartTint> MAP_CODEC = MapCodec.unit(new PartTint());

        @Override
        public int calculate(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity owner) {
            return partColor(stack);
        }

        @Override
        public MapCodec<? extends ItemTintSource> type() {
            return MAP_CODEC;
        }
    }

    public static int partColor(ItemStack stack) {
        if (partColors == null) {
            Map<Item, Integer> colors = new HashMap<>();
            ProcessingRegistry.COLORS.forEach((name, color) -> {
                var item = ProcessingRegistry.PART_ITEMS.get(name);
                if (item != null) colors.put(item.get(), 0xff000000 | color);
            });
            partColors = colors;
        }
        return partColors.getOrDefault(stack.getItem(), -1);
    }

    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        ProcessingRegistry.clientMachineTick = MachineSounds::tick;
        var machines = new RegisterMachineRenderersEvent();
        ModLoader.postEvent(machines);
        event.registerBlockEntityRenderer(
                ProcessingRegistry.BLOCK_ENTITY.get(),
                context -> new ProcessingRenderer(context, machines.renderers()));
        event.registerBlockEntityRenderer(MachinePorts.ENTITY.get(), PortMarkerRenderer::new);
    }

    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(ProcessingRegistry.MENU.get(), MachineScreen::new);
        event.register(MachinePorts.COAL_GENERATOR_MENU.get(), CoalGeneratorScreen::new);
        event.register(MachinePorts.FUEL_GENERATOR_MENU.get(), FuelGeneratorScreen::new);
    }

    public static void registerFluidExtensions(RegisterFluidModelsEvent event) {
        ProcessingFluids.DEFINITIONS.values().forEach(fluid -> {
            String texture = fluid.name.equals("enriched_lava") ? "lava" : "oxygen";
            Material still = new Material(Identifier.fromNamespaceAndPath(Main.MODID, "fluid/" + texture + "_still"));
            Material flowing = new Material(Identifier.fromNamespaceAndPath(Main.MODID, "fluid/" + texture + "_flow"));
            FluidTintSource tint = state -> fluid.color;
            event.register(new FluidModel.Unbaked(still, flowing, null, tint), fluid.source, fluid.flowing);
        });
    }

    public static void registerItemColors(RegisterColorHandlersEvent.ItemTintSources event) {
        event.register(PART_COLOR, PartTint.MAP_CODEC);
    }

    public static void registerBlockColors(RegisterColorHandlersEvent.BlockTintSources event) {
        ProcessingRegistry.COLORS.forEach((name, color) -> {
            var block = ProcessingRegistry.PART_BLOCKS.get(name);
            if (block != null) event.register(List.of(state -> 0xff000000 | color), block.get());
        });
    }

    public static void registerReloadListener(AddClientReloadListenersEvent event) {
        event.addListener(
                Identifier.fromNamespaceAndPath(Main.MODID, "processing_models"),
                (ResourceManagerReloadListener) manager -> {
                    partColors = null;
                    ProcessingRenderer.clearModels();
                    Minecraft.getInstance().execute(MachineSounds::clear);
                });
    }
}
