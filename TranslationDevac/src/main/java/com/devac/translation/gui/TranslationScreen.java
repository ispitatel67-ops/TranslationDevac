package com.devac.translation.gui;

import com.devac.translation.ai.Languages;
import com.devac.translation.config.ModConfig;
import com.devac.translation.voice.TranslationManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.LanguageInfo;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

public class TranslationScreen extends Screen {
    private final Screen parent;
    private boolean listening;

    public TranslationScreen(Screen parent) {
        super(Component.literal("Перевод"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = width / 2;
        Button voiceTab = addRenderableWidget(Button.builder(Component.literal("Голос"), b -> tab(false))
                .bounds(cx - 122, 40, 120, 20).build());
        Button listenTab = addRenderableWidget(Button.builder(Component.literal("Слушанье"), b -> tab(true))
                .bounds(cx + 2, 40, 120, 20).build());
        voiceTab.active = listening;
        listenTab.active = !listening;

        ModConfig c = ModConfig.get();
        if (listening) {
            languageButton(cx - 155, c.listenFrom, v -> c.listenFrom = v);
            languageButton(cx + 15, c.listenTo, v -> c.listenTo = v);
        } else {
            String own = c.voiceFrom.isEmpty() ? minecraft.getLanguageManager().getSelected() : c.voiceFrom;
            languageButton(cx - 155, own, v -> c.voiceFrom = v);
            languageButton(cx + 15, c.voiceTo, v -> c.voiceTo = v);
        }
        addRenderableWidget(Button.builder(Component.literal("Готово"), b -> onClose())
                .bounds(cx - 60, height - 30, 120, 20).build());
    }

    private void tab(boolean value) {
        listening = value;
        rebuildWidgets();
    }

    private void languageButton(int x, String code, Consumer<String> setter) {
        LanguageInfo info = Minecraft.getInstance().getLanguageManager().getLanguages().get(code);
        Component label = info == null ? Component.literal("Не выбрано") : info.toComponent();
        addRenderableWidget(Button.builder(label, b -> minecraft.setScreen(new LanguageListScreen(this, v -> {
            setter.accept(v);
            ModConfig.get().save();
            TranslationManager.INSTANCE.reset();
        }))).bounds(x, 90, 140, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        g.drawCenteredString(font, title, width / 2, 15, 0xFFFFFFFF);
        g.drawCenteredString(font, "—", width / 2, 96, 0xFFFFFFFF);
        g.drawCenteredString(font, listening ? "Язык собеседника → мой язык" : "Мой язык → язык для других",
                width / 2, 72, 0xFFAAAAAA);
        if (ModConfig.get().resolvedApiKey().isEmpty()) {
            g.drawCenteredString(font, "Нет API-ключа: config/translationdevac.json", width / 2, 130, 0xFFFF5555);
        }
        String target = listening ? ModConfig.get().listenTo : ModConfig.get().voiceTo;
        if (!target.isEmpty() && Languages.toModelCode(target) == null) {
            g.drawCenteredString(font, "Этот язык не поддерживается переводчиком", width / 2, 145, 0xFFFF5555);
        }
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
