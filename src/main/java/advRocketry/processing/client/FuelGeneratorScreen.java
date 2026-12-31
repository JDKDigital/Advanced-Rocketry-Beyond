package advRocketry.processing.client;

import advRocketry.client.ui.ModContainerScreen;
import advRocketry.client.ui.UiTheme;
import advRocketry.processing.FuelGeneratorBlockEntity;
import advRocketry.processing.FuelGeneratorMenu;
import advRocketry.util.Texts;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.fluids.FluidStack;

public final class FuelGeneratorScreen extends ModContainerScreen<FuelGeneratorMenu> {
    public FuelGeneratorScreen(FuelGeneratorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 176, 181);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        drawFrame(graphics);
        var fluid = new FluidStack(BuiltInRegistries.FLUID.byId(menu.value(4)), Math.max(1, menu.value(3)));
        drawFluid(graphics, fluid, menu.value(3), FuelGeneratorBlockEntity.TANK_CAPACITY, 8, 25, 160);
        drawEnergy(graphics, menu.value(0), FuelGeneratorBlockEntity.CAPACITY, 8, 45, 160);
        boolean burning = menu.value(1) > 0;
        drawPair(
                graphics,
                burning
                        ? Texts.translate("gui.adv_rocketry.ui.seconds_left", (menu.value(1) + 19) / 20)
                        : Component.translatable("gui.adv_rocketry.ui.not_running"),
                Texts.translate("gui.adv_rocketry.ui.fe_per_tick", UiTheme.number(menu.value(2))),
                8,
                67,
                160,
                burning ? UiTheme.POSITIVE : UiTheme.MUTED);
    }
}
