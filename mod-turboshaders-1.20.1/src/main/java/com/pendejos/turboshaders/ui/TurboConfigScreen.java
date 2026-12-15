package com.pendejos.turboshaders.ui;

import com.pendejos.turboshaders.config.TurboConfig;
import com.pendejos.turboshaders.util.TurboStats;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class TurboConfigScreen extends Screen {
    private Button toggleBtn;
    private Button presetBtn;

    public TurboConfigScreen() {
        super(Component.literal("TurboShaders - Optimizador"));
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int cy = this.height / 2;

        toggleBtn = this.addRenderableWidget(Button.builder(getToggleLabel(), btn -> {
            TurboConfig.ENABLED.set(!TurboConfig.ENABLED.get());
            TurboConfig.SPEC.save();
            btn.setMessage(getToggleLabel());
        }).bounds(cx - 110, cy - 30, 220, 22).build());

        presetBtn = this.addRenderableWidget(Button.builder(getPresetLabel(), btn -> {
            TurboConfig.Preset cur = TurboConfig.PRESET.get();
            TurboConfig.Preset next = switch (cur) {
                case BALANCED -> TurboConfig.Preset.MAX_FPS;
                case MAX_FPS -> TurboConfig.Preset.QUALITY;
                case QUALITY -> TurboConfig.Preset.BALANCED;
            };
            TurboConfig.applyPreset(next);
            btn.setMessage(getPresetLabel());
        }).bounds(cx - 110, cy + 2, 220, 22).build());

        this.addRenderableWidget(Button.builder(Component.literal("Cerrar"), btn -> this.onClose())
                .bounds(cx - 60, cy + 54, 120, 20).build());
    }

    private Component getToggleLabel() {
        return Component.literal(TurboConfig.ENABLED.get()
                ? "§aOptimizaciones: ACTIVADAS"
                : "§cOptimizaciones: DESACTIVADAS");
    }

    private Component getPresetLabel() {
        String name = switch (TurboConfig.PRESET.get()) {
            case MAX_FPS -> "§bMáximo FPS (Shaders ligeros)";
            case BALANCED -> "§eBalanceado (Recomendado)";
            case QUALITY -> "§aCalidad Alta";
        };
        return Component.literal("Perfil: " + name);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g);

        int w = 280;
        int h = 156;
        int x = this.width / 2 - w / 2;
        int y = this.height / 2 - h / 2 + 8;

        g.fill(x, y, x + w, y + h, 0xDD10131C);
        g.renderOutline(x, y, w, h, 0xFF3A86FF);

        g.drawCenteredString(this.font, "§b§lTURBOSHADERS (1.20.1)", this.width / 2, y + 12, 0xFFFFFFFF);
        g.drawCenteredString(this.font, "§7Compatible con Oculus + Embeddium", this.width / 2, y + 25, 0xFFAAAAAA);

        String stats = String.format("§7Ahorrados -> BE: §f%d §7| Entidades: §f%d §7| Partículas: §f%d",
                TurboStats.CULLED_BLOCK_ENTITIES.get(),
                TurboStats.CULLED_ENTITIES.get(),
                TurboStats.CULLED_PARTICLES.get());
        g.drawCenteredString(this.font, stats, this.width / 2, y + 110, 0xFFCCCCCC);

        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
