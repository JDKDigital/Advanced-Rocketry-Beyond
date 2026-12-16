package advRocketry.space;

import advRocketry.testing.GameTest;
import advRocketry.testing.GameTestHolder;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.gametest.framework.GameTestHelper;

@GameTestHolder("adv_rocketry")
public final class GalaxyMigrationTests {
    @GameTest(template = "empty")
    public static void legacyGalaxyFileIsCopiedToWhereTheGalaxyIsRead(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        GalaxyData.get(server).setDirty();
        server.overworld().getDataStorage().saveAndJoin();
        Path overworldData = GalaxyData.overworldData(server);
        helper.assertTrue(
                Files.exists(GalaxyData.file(overworldData)),
                "Galaxy data is not saved in the folder the legacy file is copied to");
        try {
            Path world = Files.createTempDirectory("ar-galaxy-migration");
            Path legacyData = Files.createDirectories(world.resolve("data"));
            Path newData = world.resolve("dimensions/minecraft/overworld/data");
            Files.writeString(legacyData.resolve("advanced_rocketry_galaxy.dat"), "legacy");
            helper.assertTrue(GalaxyData.copyLegacyFile(legacyData, newData), "Legacy galaxy file was not copied");
            helper.assertTrue(
                    Files.readString(GalaxyData.file(newData)).equals("legacy"),
                    "Copied galaxy file does not match the legacy one");
            Files.writeString(legacyData.resolve("advanced_rocketry_galaxy.dat"), "changed");
            helper.assertTrue(
                    !GalaxyData.copyLegacyFile(legacyData, newData)
                            && Files.readString(GalaxyData.file(newData)).equals("legacy"),
                    "Existing galaxy data was overwritten by the legacy file");
            helper.assertTrue(
                    !GalaxyData.copyLegacyFile(world.resolve("missing"), world.resolve("other")),
                    "Migration reported a copy with no legacy file");
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        helper.succeed();
    }
}
