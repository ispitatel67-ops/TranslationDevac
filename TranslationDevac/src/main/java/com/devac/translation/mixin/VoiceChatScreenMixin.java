package com.devac.translation.mixin;

import com.devac.translation.gui.TranslationScreen;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "de.maxhenkel.voicechat.gui.VoiceChatScreen")
public abstract class VoiceChatScreenMixin extends Screen {

    private VoiceChatScreenMixin(Component title) {
        super(title);
    }

    // init - в dev-среде, method_25426 - в обычной игре (intermediary)
    @Inject(method = {"init()V", "method_25426()V"}, at = @At("TAIL"), remap = false)
    private void translationdevac$addButton(CallbackInfo ci) {
        int bottom = this.height / 2;
        for (GuiEventListener child : this.children()) {
            if (child instanceof AbstractWidget widget) bottom = Math.max(bottom, widget.getBottom());
        }
        int y = Math.min(bottom + 12, this.height - 22);
        this.addRenderableWidget(Button.builder(Component.literal("Перевод"),
                        b -> this.minecraft.setScreen(new TranslationScreen(this)))
                .bounds(this.width / 2 - 60, y, 120, 20)
                .build());
    }
}
