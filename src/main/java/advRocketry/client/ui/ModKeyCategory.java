package advRocketry.client.ui;

import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public final class ModKeyCategory {
    public static final KeyMapping.Category MAIN =
            new KeyMapping.Category(Identifier.fromNamespaceAndPath("adv_rocketry", "main"));

    private ModKeyCategory() {}
}
