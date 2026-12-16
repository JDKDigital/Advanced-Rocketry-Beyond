package advRocketry.space;

import net.minecraft.world.level.saveddata.WeatherData;

public final class PlanetWeather {
    private static final int HELD = 1 << 20;

    private PlanetWeather() {}

    public static void follow(WeatherData server, WeatherData local, Planet planet) {
        local.setClearWeatherTime(0);
        local.setRainTime(HELD);
        local.setThunderTime(HELD);
        local.setRaining(planet.breathable() && server.isRaining());
        local.setThundering(planet.atmosphere > 200 && server.isThundering());
    }
}
