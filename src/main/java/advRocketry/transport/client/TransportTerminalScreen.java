package advRocketry.transport.client;

import advRocketry.client.ui.ModContainerScreen;
import advRocketry.client.ui.UiEditBox;
import advRocketry.client.ui.UiTheme;
import advRocketry.transport.TransportTagEdit;
import advRocketry.transport.TransportTerminalMenu;
import advRocketry.util.Texts;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

public final class TransportTerminalScreen extends ModContainerScreen<TransportTerminalMenu> {
    private Button previous;
    private Button next;

    public TransportTerminalScreen(TransportTerminalMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 300, 237);
    }

    @Override
    protected void init() {
        super.init();
        Component label = Component.translatable("gui.adv_rocketry.terminal.search");
        var search = addRenderableWidget(new UiEditBox(font, leftPos + 7, topPos + 22, 164, 17, label));
        search.setMaxLength(128);
        search.setHint(label);
        search.setResponder(
                value -> ClientPacketDistributor.sendToServer(new TransportTagEdit(menu.containerId, 0, 0, value)));
        search.setTooltip(Tooltip.create(Component.translatable("gui.adv_rocketry.terminal.search_help")));
        previous = action("gui.adv_rocketry.terminal.previous", 0, 7, 122, 54);
        next = action("gui.adv_rocketry.terminal.next", 1, 63, 122, 44);
        action("gui.adv_rocketry.terminal.deposit", 2, 109, 122, 76);
        action("gui.adv_rocketry.terminal.refill", 3, 190, 122, 91);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        previous.active = menu.value(0) > 0;
        next.active = menu.value(0) + 1 < menu.value(1);
    }

    @Override
    protected void panels(GuiGraphicsExtractor graphics) {
        UiTheme.card(graphics, 182, 22, 110, 96);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int x, int y) {
        drawFrame(graphics);
        String key = menu.value(2) == 1 ? "scanning" : menu.value(2) == 2 ? "limited" : "page";
        drawPair(
                graphics,
                Component.empty(),
                Texts.translate("gui.adv_rocketry.terminal." + key, menu.value(0) + 1, Math.max(1, menu.value(1))),
                130,
                inventoryLabelY,
                162,
                UiTheme.MUTED);
        drawLine(graphics, Component.translatable("gui.adv_rocketry.terminal.crafting"), 190, 28, 90, UiTheme.MUTED);
    }
}
