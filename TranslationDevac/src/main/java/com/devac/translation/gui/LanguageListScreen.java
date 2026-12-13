package com.devac.translation.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.function.Consumer;

/** Прокручиваемый список всех языков Minecraft с поиском. */
public class LanguageListScreen extends Screen {
    private final Screen parent;
    private final Consumer<String> onPick;
    private LanguageList list;

    public LanguageListScreen(Screen parent, Consumer<String> onPick) {
        super(Component.literal("Выбор языка"));
        this.parent = parent;
        this.onPick = onPick;
    }

    @Override
    protected void init() {
        EditBox search = new EditBox(font, width / 2 - 100, 28, 200, 18, Component.literal("Поиск"));
        list = new LanguageList(minecraft, width, height - 92, 54);
        search.setResponder(list::fill);
        addRenderableWidget(search);
        addRenderableWidget(list);
        addRenderableWidget(Button.builder(Component.literal("Назад"), b -> onClose())
                .bounds(width / 2 - 60, height - 30, 120, 20).build());
        list.fill("");
        setInitialFocus(search);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        g.drawCenteredString(font, title, width / 2, 12, 0xFFFFFFFF);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    private class LanguageList extends ObjectSelectionList<LanguageList.Row> {
        LanguageList(Minecraft mc, int width, int height, int y) {
            super(mc, width, height, y, 18);
        }

        void fill(String query) {
            clearEntries();
            String q = query.toLowerCase(Locale.ROOT);
            if (q.isEmpty()) addEntry(new Row("", Component.literal("Не выбрано")));
            minecraft.getLanguageManager().getLanguages().forEach((code, info) -> {
                Component name = info.toComponent();
                if (code.contains(q) || name.getString().toLowerCase(Locale.ROOT).contains(q)) {
                    addEntry(new Row(code, name));
                }
            });
            setScrollAmount(0);
        }

        @Override
        public void setSelected(Row row) {
            super.setSelected(row);
            if (row != null) {
                onPick.accept(row.code);
                LanguageListScreen.this.onClose();
            }
        }

        @Override
        public int getRowWidth() {
            return 260;
        }

        class Row extends ObjectSelectionList.Entry<Row> {
            private final String code;
            private final Component name;

            Row(String code, Component name) {
                this.code = code;
                this.name = name;
            }

            @Override
            public void renderContent(GuiGraphics g, int mouseX, int mouseY, boolean hovered, float delta) {
                g.drawCenteredString(font, name, getContentX() + getContentWidth() / 2,
                        getContentY() + 3, hovered ? 0xFFFFFF55 : 0xFFFFFFFF);
            }

            @Override
            public Component getNarration() {
                return name;
            }
        }
    }
}
