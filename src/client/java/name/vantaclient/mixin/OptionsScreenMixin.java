package name.vantaclient.mixin;

import name.vantaclient.client.config.VantaClientPreferences;
import name.vantaclient.client.gui.VantaOptionsHubUi;
import name.vantaclient.mixin.accessor.ScreenAccessor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

/** Lays the Options hub out as category tiles. */
@Mixin(OptionsScreen.class)
public abstract class OptionsScreenMixin {
    @Inject(method = "init", at = @At("TAIL"))
    private void vanta$tiles(CallbackInfo ci) {
        if (!VantaClientPreferences.get().vantaWidgets) return;
        Screen screen = (Screen) (Object) this;
        List<AbstractWidget> widgets = new ArrayList<>();
        for (GuiEventListener child : screen.children()) {
            if (child instanceof StringWidget label) {
                label.setVisible(false);
            } else if (child instanceof AbstractWidget widget && widget.isVisible()) {
                widgets.add(widget);
            }
        }
        if (widgets.isEmpty()) return;
        // First in the list, so the card sits behind the vanilla controls that stay visible (sliders).
        ((ScreenAccessor) (Object) this).vanta$renderables().add(0, VantaOptionsHubUi.create(screen, widgets));
    }
}
