package name.vantaclient.client.feature;

public final class NowPlayingFeature extends ToggleFeature {
    public static final NowPlayingFeature INSTANCE = new NowPlayingFeature();

    private NowPlayingFeature() {
        super("Now Playing", "Shows the song or video playing on your PC, with play and skip keys. Windows only.", Category.HUD,
                config -> config.nowPlaying, (config, value) -> config.nowPlaying = value);
    }
}
