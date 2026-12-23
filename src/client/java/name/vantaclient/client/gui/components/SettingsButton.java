package name.vantaclient.client.gui.components;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class SettingsButton extends AbstractWidget {

    private final Runnable action;

    public SettingsButton(
            int x,
            int y,
            Runnable action
    ) {
        super(
                x,
                y,
                20,
                28,
                Component.literal("Settings")
        );

        this.action = action;
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        float partialTick = graphics.partialTicks();
        boolean hovered = isHovered();

        int background = hovered
                ? 0xFF313234
                : 0xFF202123;

        graphics.fill(
                getX(),
                getY(),
                getX() + width,
                getY() + height,
                background
        );

        // Arrow
        int arrowColor = hovered
                ? 0xFFFFFFFF
                : 0xFFAAAAAA;

        graphics.text(
                net.minecraft.client.Minecraft.getInstance().font,
                ">",
                getX() + 7,
                getY() + 9,
                arrowColor, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean bl) {
        if (!isActive()) {
            return false;
        }

        if (isMouseOver(event.x(), event.y())) {
            action.run();
            playDownSound(
                    net.minecraft.client.Minecraft.getInstance()
                            .getSoundManager()
            );
            return true;
        }

        return false;
    }

    @Override
    protected void updateWidgetNarration(
            NarrationElementOutput narration
    ) {
        narration.add(
                NarratedElementType.TITLE,
                Component.literal("Open feature settings")
        );
    }
}