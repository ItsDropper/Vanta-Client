import name.vantaclient.client.util.media.WindowsMedia;

/** Run on Windows in CI: reaches the real media service through the same code the game uses. */
public class MediaCheck {
    public static void main(String[] args) {
        WindowsMedia media = new WindowsMedia();
        for (int i = 0; i < 20; i++) {
            System.out.println("current session: " + media.current());
        }
        media.artwork();
        media.playPause();
        System.out.println("media service reachable");
    }
}
