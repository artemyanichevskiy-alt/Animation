package com.animstudio;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

public class AnimStudioClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        WorldRenderEvents.START.register(ctx -> Studio.worldTick());
        WorldRenderEvents.AFTER_ENTITIES.register(StudioRenderer::render);

        // Кнопка «Анимация» внизу меню паузы (Esc)
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof GameMenuScreen && client.world != null) {
                Screens.getButtons(screen).add(
                        ButtonWidget.builder(Text.literal("Анимация"), b -> client.setScreen(new StudioScreen()))
                                .dimensions(w / 2 - 102, h - 28, 204, 20).build());
            }
        });
    }
}
