package com.pendejos.progresion.ui;

import com.pendejos.progresion.BlockedRegistry;
import com.pendejos.progresion.ProgresionState;
import com.pendejos.progresion.net.ProgresionNetwork;
import com.pendejos.progresion.net.ToggleLockPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;

public class ProgresionPanelScreen extends Screen {
    private static final int ITEMS_PER_PAGE = 10;

    private record TabDef(String title, List<String> entries) {}

    private final List<TabDef> tabs = List.of(
            new TabDef("Dimensiones", BlockedRegistry.DIMENSION_ENTRIES),
            new TabDef("Diamante", BlockedRegistry.DIAMOND_ITEMS),
            new TabDef("Netherite", BlockedRegistry.NETHERITE_ITEMS),
            new TabDef("Alex's Caves", BlockedRegistry.ALEXSCAVES_CRAFT_ITEMS),
            new TabDef("Otros", BlockedRegistry.OTHER_ITEMS)
    );

    private int activeTab = 0;
    private int page = 0;

    private final List<Button> tabButtons = new ArrayList<>();
    private final List<Button> itemButtons = new ArrayList<>();
    private final List<String> visibleIds = new ArrayList<>();
    private Button prevPageBtn;
    private Button nextPageBtn;

    public ProgresionPanelScreen() {
        super(Component.literal("Panel de Progresión"));
    }

    @Override
    protected void init() {
        buildPanelWidgets();
    }

    private void buildPanelWidgets() {
        this.clearWidgets();
        tabButtons.clear();
        itemButtons.clear();
        visibleIds.clear();

        int panelW = 368;
        int panelH = 240;
        int left = this.width / 2 - panelW / 2;
        int top = this.height / 2 - panelH / 2;

        // 5 category tabs
        int tabW = 68;
        int gap = 4;
        int tabStartX = left + (panelW - (tabs.size() * tabW + (tabs.size() - 1) * gap)) / 2;
        int tabY = top + 28;
        for (int i = 0; i < tabs.size(); i++) {
            final int idx = i;
            String label = (i == activeTab ? "§b" : "§7") + tabs.get(i).title();
            Button tb = this.addRenderableWidget(Button.builder(Component.literal(label), b -> {
                activeTab = idx;
                page = 0;
                buildPanelWidgets();
            }).bounds(tabStartX + i * (tabW + gap), tabY, tabW, 20).build());
            tabButtons.add(tb);
        }

        // Items grid (2 columns x 5 rows)
        List<String> entries = tabs.get(activeTab).entries();
        int totalPages = Math.max(1, (int) Math.ceil(entries.size() / (double) ITEMS_PER_PAGE));
        if (page >= totalPages) page = totalPages - 1;

        int start = page * ITEMS_PER_PAGE;
        int end = Math.min(entries.size(), start + ITEMS_PER_PAGE);

        int colW = 168;
        int rowH = 22;
        int gridX = left + 12;
        int gridY = top + 56;

        for (int i = start; i < end; i++) {
            int local = i - start;
            int col = local % 2;
            int row = local / 2;
            String entryId = entries.get(i);
            visibleIds.add(entryId);

            int bx = gridX + col * (colW + 8);
            int by = gridY + row * (rowH + 4);

            Button ib = this.addRenderableWidget(Button.builder(formatEntryLabel(entryId), b -> {
                boolean currentlyBlocked = ProgresionState.isEntryBlocked(entryId, true);
                ProgresionNetwork.CHANNEL.sendToServer(new ToggleLockPacket(List.of(entryId), currentlyBlocked));
            }).bounds(bx, by, colW, rowH).build());
            itemButtons.add(ib);
        }

        // Bottom controls
        int botY = top + panelH - 30;
        prevPageBtn = this.addRenderableWidget(Button.builder(Component.literal("◀"), b -> {
            if (page > 0) {
                page--;
                buildPanelWidgets();
            }
        }).bounds(left + 12, botY, 24, 20).build());
        prevPageBtn.active = page > 0;

        nextPageBtn = this.addRenderableWidget(Button.builder(Component.literal("▶"), b -> {
            if (page + 1 < totalPages) {
                page++;
                buildPanelWidgets();
            }
        }).bounds(left + 40, botY, 24, 20).build());
        nextPageBtn.active = page + 1 < totalPages;

        this.addRenderableWidget(Button.builder(Component.literal("§aDesbloq. pestaña"), b ->
                ProgresionNetwork.CHANNEL.sendToServer(new ToggleLockPacket(entries, true)))
                .bounds(left + 76, botY, 106, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("§cBloq. pestaña"), b ->
                ProgresionNetwork.CHANNEL.sendToServer(new ToggleLockPacket(entries, false)))
                .bounds(left + 186, botY, 96, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Cerrar"), b -> this.onClose())
                .bounds(left + panelW - 76, botY, 64, 20).build());
    }

    public void refreshButtons() {
        for (int i = 0; i < itemButtons.size() && i < visibleIds.size(); i++) {
            itemButtons.get(i).setMessage(formatEntryLabel(visibleIds.get(i)));
        }
    }

    private Component formatEntryLabel(String id) {
        boolean blocked = ProgresionState.isEntryBlocked(id, true);
        String icon = blocked ? "§c✖ " : "§a✔ ";
        String name = resolveDisplayName(id);
        if (name.length() > 21) {
            name = name.substring(0, 19) + "..";
        }
        return Component.literal(icon + (blocked ? "§7" : "§f") + name);
    }

    private String resolveDisplayName(String id) {
        if (ProgresionState.DIM_NETHER.equals(id)) return "Nether (Dimensión)";
        if (ProgresionState.DIM_END.equals(id)) return "End (Dimensión)";

        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl != null) {
            Item item = ForgeRegistries.ITEMS.getValue(rl);
            if (item != null && item != Items.AIR) {
                return new ItemStack(item).getHoverName().getString();
            }
        }
        return id;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g);

        int panelW = 368;
        int panelH = 240;
        int left = this.width / 2 - panelW / 2;
        int top = this.height / 2 - panelH / 2;

        g.fill(left, top, left + panelW, top + panelH, 0xE610131C);
        g.renderOutline(left, top, panelW, panelH, 0xFFF59E0B);

        g.drawCenteredString(this.font, "§6§lPANEL DE PROGRESIÓN (Baleada_Sencilla)", this.width / 2, top + 10, 0xFFFFFFFF);

        List<String> entries = tabs.get(activeTab).entries();
        int totalPages = Math.max(1, (int) Math.ceil(entries.size() / (double) ITEMS_PER_PAGE));
        g.drawString(this.font, "§7Pág. " + (page + 1) + "/" + totalPages, left + 14, top + panelH - 44, 0xFFAAAAAA, false);
        g.drawString(this.font, "§a✔ Habilitado   §c✖ Bloqueado", left + 188, top + panelH - 44, 0xFFCCCCCC, false);

        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
