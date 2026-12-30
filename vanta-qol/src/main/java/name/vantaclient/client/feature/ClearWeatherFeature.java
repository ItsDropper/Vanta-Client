package name.vantaclient.client.feature;

public final class ClearWeatherFeature extends ToggleFeature {
    public static final ClearWeatherFeature INSTANCE = new ClearWeatherFeature();

    private ClearWeatherFeature() {
        super("Clear Weather", "Hides rain, snow and storm darkness on your screen.", Category.VISUAL,
                config -> config.clearWeather, (config, value) -> config.clearWeather = value);
    }
}
