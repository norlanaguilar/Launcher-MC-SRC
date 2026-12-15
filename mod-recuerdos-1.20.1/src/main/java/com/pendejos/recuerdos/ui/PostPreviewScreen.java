package com.pendejos.recuerdos.ui;

import com.mojang.blaze3d.platform.NativeImage;
import com.pendejos.recuerdos.RecuerdosMod;
import com.pendejos.recuerdos.upload.SupabaseUploader;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.io.File;
import java.io.FileInputStream;

public class PostPreviewScreen extends Screen {
    public enum MediaType {
        PHOTO, VIDEO
    }

    private final File mediaFile;
    private final MediaType mediaType;
    private final File previewImageFile;

    private ResourceLocation previewTextureLoc;
    private DynamicTexture previewTexture;
    private int imgWidth = 16;
    private int imgHeight = 9;

    private EditBox captionBox;
    private Button uploadButton;
    private Button saveLocalButton;
    private Button discardButton;
    private boolean uploading = false;
    private String statusMessage = "";

    public PostPreviewScreen(File mediaFile, MediaType mediaType, File previewImageFile) {
        super(Component.literal("Publicar Recuerdo"));
        this.mediaFile = mediaFile;
        this.mediaType = mediaType;
        this.previewImageFile = previewImageFile;
    }

    @Override
    protected void init() {
        loadPreviewTexture();

        int centerX = this.width / 2;
        int boxW = 320;
        int bottomY = this.height / 2 + 60;

        this.captionBox = new EditBox(this.font, centerX - boxW / 2, bottomY, boxW, 22,
                Component.literal("Escribe una descripción..."));
        this.captionBox.setMaxLength(280);
        this.captionBox.setHint(Component.literal("Escribe un texto para tu publicación..."));
        this.addRenderableWidget(this.captionBox);
        this.setInitialFocus(this.captionBox);

        int btnY = bottomY + 30;
        this.uploadButton = this.addRenderableWidget(Button.builder(Component.literal("Subir a Recuerdos"), btn -> startUpload())
                .bounds(centerX - boxW / 2, btnY, 130, 22).build());

        this.saveLocalButton = this.addRenderableWidget(Button.builder(Component.literal("Solo Guardar"), btn -> saveOnlyLocal())
                .bounds(centerX - boxW / 2 + 136, btnY, 92, 22).build());

        this.discardButton = this.addRenderableWidget(Button.builder(Component.literal("Descartar"), btn -> discardAndClose())
                .bounds(centerX - boxW / 2 + 234, btnY, 86, 22).build());

        if (this.mediaType == MediaType.VIDEO) {
            this.addRenderableWidget(Button.builder(Component.literal("Abrir Video"), btn -> Util.getPlatform().openFile(mediaFile))
                    .bounds(centerX - 55, btnY + 28, 110, 20).build());
        }
    }

    private void loadPreviewTexture() {
        if (previewTextureLoc != null || this.minecraft == null || previewImageFile == null || !previewImageFile.isFile()) {
            return;
        }
        try (FileInputStream fis = new FileInputStream(previewImageFile)) {
            NativeImage img = NativeImage.read(fis);
            imgWidth = Math.max(1, img.getWidth());
            imgHeight = Math.max(1, img.getHeight());
            previewTexture = new DynamicTexture(img);
            previewTextureLoc = this.minecraft.getTextureManager().register("recuerdos_preview", previewTexture);
        } catch (Exception e) {
            RecuerdosMod.LOGGER.warn("No se pudo cargar vista previa de Recuerdos", e);
        }
    }

    private void startUpload() {
        if (uploading || this.minecraft == null) return;
        uploading = true;
        uploadButton.active = false;
        saveLocalButton.active = false;
        discardButton.active = false;
        uploadButton.setMessage(Component.literal("Subiendo..."));
        statusMessage = "§eSubiendo publicación a Recuerdos...";

        String caption = captionBox.getValue();
        boolean isVideo = (mediaType == MediaType.VIDEO);

        SupabaseUploader.uploadPostAsync(this.minecraft, mediaFile, isVideo, caption,
                () -> {
                    cleanupTempFiles();
                    if (this.minecraft.player != null) {
                        this.minecraft.player.displayClientMessage(
                                Component.literal("§a[Recuerdos] ¡Tu " + (isVideo ? "video" : "foto") + " se publicó con éxito! Míralo en el Launcher."),
                                false
                        );
                    }
                    this.onClose();
                },
                err -> {
                    uploading = false;
                    uploadButton.active = true;
                    saveLocalButton.active = true;
                    discardButton.active = true;
                    uploadButton.setMessage(Component.literal("Reintentar Subida"));
                    statusMessage = "§cError: " + err;
                });
    }

    private void saveOnlyLocal() {
        if (this.minecraft == null) return;
        try {
            File saved = SupabaseUploader.saveLocally(this.minecraft.gameDirectory, mediaFile);
            cleanupTempFiles();
            if (this.minecraft.player != null) {
                this.minecraft.player.displayClientMessage(
                        Component.literal("§b[Recuerdos] Guardado localmente en: " + saved.getName()),
                        false
                );
            }
            this.onClose();
        } catch (Exception e) {
            statusMessage = "§cError guardando local: " + e.getMessage();
        }
    }

    private void discardAndClose() {
        cleanupTempFiles();
        this.onClose();
    }

    private void cleanupTempFiles() {
        if (mediaFile != null && mediaFile.exists() && mediaFile.getParentFile() != null
                && mediaFile.getParentFile().getName().equals("pending")) {
            mediaFile.delete();
        }
        if (previewImageFile != null && !previewImageFile.equals(mediaFile) && previewImageFile.exists()) {
            previewImageFile.delete();
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(guiGraphics);

        int panelW = 356;
        int panelH = (mediaType == MediaType.VIDEO) ? 268 : 244;
        int panelX = this.width / 2 - panelW / 2;
        int panelY = this.height / 2 - panelH / 2 + 6;

        guiGraphics.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xE012141C);
        guiGraphics.renderOutline(panelX, panelY, panelW, panelH, 0xFF4CC9F0);

        String title = (mediaType == MediaType.VIDEO) ? "§b§lNUEVO VIDEO (10s)" : "§b§lNUEVA FOTO";
        guiGraphics.drawCenteredString(this.font, title, this.width / 2, panelY + 10, 0xFFFFFFFF);

        // Preview frame area
        int maxPrevW = 260;
        int maxPrevH = 135;
        float ratio = (float) imgWidth / (float) imgHeight;
        int drawW = maxPrevW;
        int drawH = Math.round(drawW / ratio);
        if (drawH > maxPrevH) {
            drawH = maxPrevH;
            drawW = Math.round(drawH * ratio);
        }
        int prevX = this.width / 2 - drawW / 2;
        int prevY = panelY + 26 + (maxPrevH - drawH) / 2;

        guiGraphics.fill(prevX - 2, prevY - 2, prevX + drawW + 2, prevY + drawH + 2, 0xFF000000);
        if (previewTextureLoc != null) {
            guiGraphics.blit(previewTextureLoc, prevX, prevY, 0, 0, drawW, drawH, drawW, drawH);
        } else {
            guiGraphics.drawCenteredString(this.font, "Vista previa lista", this.width / 2, prevY + drawH / 2 - 4, 0xFFAAAAAA);
        }

        if (mediaType == MediaType.VIDEO) {
            guiGraphics.fill(prevX + 6, prevY + 6, prevX + 94, prevY + 20, 0xCC000000);
            guiGraphics.drawString(this.font, "§c● §fVIDEO + AUDIO", prevX + 10, prevY + 9, 0xFFFFFFFF, false);
        }

        if (!statusMessage.isEmpty()) {
            guiGraphics.drawCenteredString(this.font, statusMessage, this.width / 2, panelY + panelH - 14, 0xFFFFFFFF);
        }

        super.render(guiGraphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        if (previewTexture != null) {
            previewTexture.close();
            previewTexture = null;
        }
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
