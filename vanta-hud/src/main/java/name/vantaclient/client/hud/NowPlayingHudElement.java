package name.vantaclient.client.hud;

import name.vantaclient.client.config.DropperUtilsConfig;
import name.vantaclient.client.feature.HudEditorFeature;
import name.vantaclient.client.feature.NowPlayingFeature;
import name.vantaclient.client.gui.nvg.Vg;
import name.vantaclient.client.hudeditor.HudElement;
import name.vantaclient.client.util.media.NowPlayingService;
import name.vantaclient.client.util.media.WindowsMedia;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class NowPlayingHudElement extends HudElement {
    private static final int ART = 32;
    private static final int TEXT_WIDTH = 140;

    public NowPlayingHudElement() {
        super(DropperUtilsConfig.get().nowPlayingX, DropperUtilsConfig.get().nowPlayingY);
        scale = DropperUtilsConfig.get().nowPlayingScale;
    }

    @Override public String getDisplayName() { return "Now playing"; }

    @Override public ItemStack getLibraryIcon() { return new ItemStack(Items.MUSIC_DISC_CAT); }

    @Override public boolean isPlaced() { return NowPlayingFeature.INSTANCE.isEnabled(); }

    @Override public void setPlaced(boolean placed) { NowPlayingFeature.INSTANCE.setEnabled(placed); }

    @Override public boolean shouldRender() { return isPlaced(); }

    @Override public void savePosition() {
        DropperUtilsConfig config = DropperUtilsConfig.get();
        config.nowPlayingX = xPercent;
        config.nowPlayingY = yPercent;
        DropperUtilsConfig.save();
    }

    @Override public void setScale(float value) {
        super.setScale(value);
        DropperUtilsConfig.get().nowPlayingScale = scale;
        DropperUtilsConfig.save();
    }

    /** A sample stands in while editing the layout and nothing is playing. */
    private static WindowsMedia.Track shown() {
        WindowsMedia.Track track = NowPlayingService.track();
        if (track != null) return track;
        return HudEditorFeature.INSTANCE.isEnabled() || HudPaint.isPreview()
                ? new WindowsMedia.Track("", "Song title", "Artist", WindowsMedia.PLAYING) : null;
    }

    private static String fit(String text) {
        var font = Minecraft.getInstance().font;
        if (HudText.width(text) <= TEXT_WIDTH) return text;
        String cut = font.plainSubstrByWidth(text, TEXT_WIDTH - font.width("..."));
        return cut + "...";
    }

    @Override protected void renderElement(GuiGraphics graphics) {
        WindowsMedia.Track track = shown();
        if (track == null) return;
        HudPaint.panel(graphics, 0, 0, getWidth(), getHeight(), 0xB0101014);
        byte[] art = DropperUtilsConfig.get().nowPlayingArtwork ? NowPlayingService.artwork() : null;
        if (art != null && !HudPaint.isPreview() && Vg.beginUnderlay()) {
            Vg.imagePng(graphics, "vanta-now-playing-" + java.util.Arrays.hashCode(art), art, 4, 4, ART, ART);
            Vg.endUnderlay();
        } else {
            HudPaint.fill(graphics, 4, 4, ART, ART, 6, 0xFF2A2A34);
            graphics.renderItem(new ItemStack(Items.MUSIC_DISC_CAT), 12, 12);
        }
        int x = ART + 10;
        HudText.draw(graphics, fit(track.title()), x, 8, HudText.INK);
        HudText.draw(graphics, fit(track.artist()), x, 19, 0xFFB4B4C0);
        // Play triangle or pause bars.
        int ix = getWidth() - 12;
        if (track.playing()) {
            for (int i = 0; i < 4; i++) graphics.fill(ix + i * 2, 15 + i, ix + i * 2 + 2, 24 - i, 0xFF7CF0A0);
        } else {
            graphics.fill(ix, 15, ix + 2, 24, 0xFFB4B4C0);
            graphics.fill(ix + 5, 15, ix + 7, 24, 0xFFB4B4C0);
        }
    }

    @Override public int getWidth() { return ART + TEXT_WIDTH + 30; }

    @Override public int getHeight() { return ART + 8; }
}
