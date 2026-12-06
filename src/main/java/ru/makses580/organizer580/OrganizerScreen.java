package ru.makses580.organizer580;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class OrganizerScreen extends EffectRenderingInventoryScreen<InventoryMenu> {

    public static final ResourceLocation INVENTORY_LOCATION = ResourceLocation.parse("minecraft:textures/gui/container/inventory.png");
    public static final ResourceLocation RECIPE_BOOK_LOCATION = ResourceLocation.parse("minecraft:textures/gui/recipe_book.png");

    public static final ResourceLocation SETTINGS_TEXTURE = ResourceLocation.parse("organizer580:textures/gui/settings_button.png");
    public static final ResourceLocation SETTINGS_TEXTURE_HIGHLIGHTED = ResourceLocation.parse("organizer580:textures/gui/settings_button_highlighted.png");

    private static final ResourceLocation RECIPE_BUTTON_NORMAL = ResourceLocation.parse("recipe_book/button");

    private static final WidgetSprites RECIPE_BUTTON_SPRITES = new WidgetSprites(
            RECIPE_BUTTON_NORMAL,
            ResourceLocation.parse("recipe_book/button_highlighted")
    );

    private static final int PANEL_WIDTH = 147;
    private static final int PANEL_HEIGHT = 166;
    private static final int CONTENT_OFFSET_X = 10;
    private static final int CONTENT_OFFSET_Y = 32;
    private static final int CONTENT_WIDTH = 127;
    private static final int CONTENT_HEIGHT = 124;

    private static final int BTN_W = 20;
    private static final int BTN_H = 18;
    private static final int LIST_ROW_HEIGHT = 24;
    private static final int GRID_COLS = 4;
    private static final int GRID_GAP = 8;
    private static final int GRID_ROW_HEIGHT = 24;
    private static final int SETTINGS_ROW_HEIGHT = 18;

    private static class SettingsToggleButton extends Button {
        private boolean open;

        public SettingsToggleButton(int x, int y, boolean initialOpen, OnPress onPress) {
            super(x, y, 26, 16, Component.empty(), onPress, DEFAULT_NARRATION);
            this.open = initialOpen;
            updateTooltip();
        }

        public void setOpen(boolean open) {
            this.open = open;
            updateTooltip();
        }

        private void updateTooltip() {
            this.setTooltip(Tooltip.create(Component.translatable(
                    this.open ? "organizer580.settings.back_tooltip" : "organizer580.settings.tooltip"
            )));
        }

        @Override
        public void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
            ResourceLocation tex = this.isHovered() ? SETTINGS_TEXTURE_HIGHLIGHTED : SETTINGS_TEXTURE;
            guiGraphics.blit(tex, this.getX(), this.getY(), 0, 0, this.width, this.height, this.width, this.height);
        }
    }

    private final List<OrganizerEntry> filteredEntries = new ArrayList<>();
    private EditBox searchBox;
    private EditBox boxGlowColor1;
    private EditBox boxGlowColor2;
    private SettingsToggleButton settingsButton;

    private boolean settingsOpen = false;
    private boolean isSyncingColorBoxes = false;
    private float scrollAmount = 0.0f;
    private boolean isDraggingScrollbar = false;

    public OrganizerScreen(Player player) {
        this(player.inventoryMenu, player.getInventory(), Component.translatable("container.crafting"));
    }

    public OrganizerScreen(InventoryMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, Component.translatable("container.crafting"));
        this.titleLabelX = 97;
        this.titleLabelY = 6;
        this.inventoryLabelX = -9999;
    }

    @Override
    protected void init() {
        super.init();

        this.leftPos = (this.width - 176) / 2 + 77;
        int panelX = this.leftPos - 149;
        int panelY = this.topPos;

        if (!OrganizerConfig.isRecipeBookInOrganizer()) {
            this.addRenderableWidget(new ImageButton(
                    this.leftPos + 104, this.topPos + 61, 20, 18, RECIPE_BUTTON_SPRITES,
                    b -> OrganizerClientHandler.openVanillaRecipeBook()
            ));
        }

        this.addRenderableWidget(new OrganizerClientHandler.OrganizerInventoryButton(this, true));

        String prevSearch = this.searchBox != null ? this.searchBox.getValue() : "";
        this.searchBox = new EditBox(this.font, panelX + 25, panelY + 13, 81, 14, Component.translatable("itemGroup.search"));
        this.searchBox.setMaxLength(50);
        this.searchBox.setBordered(true);
        this.searchBox.setVisible(!this.settingsOpen);
        this.searchBox.setTextColor(0xE0E0E0);
        this.searchBox.setHint(Component.translatable("gui.recipebook.search_hint").withStyle(ChatFormatting.ITALIC, ChatFormatting.GRAY));
        this.searchBox.setValue(prevSearch);
        this.searchBox.setResponder(text -> {
            this.scrollAmount = 0.0f;
            updateFilteredEntries();
        });
        this.addRenderableWidget(this.searchBox);

        this.boxGlowColor1 = new EditBox(this.font, panelX + 21, panelY + 50, 44, 14, Component.literal("HEX1"));
        this.boxGlowColor1.setMaxLength(6);
        this.boxGlowColor1.setVisible(false);
        this.boxGlowColor1.setTextColor(0xE0E0E0);
        this.boxGlowColor1.setResponder(v -> {
            if (this.isSyncingColorBoxes) return;
            String clean = v.replace("#", "").trim().toUpperCase(Locale.ROOT);
            if (clean.matches("[0-9A-F]{6}")) {
                OrganizerConfig.setGlowColorHex(clean);
            }
        });
        this.addRenderableWidget(this.boxGlowColor1);

        this.boxGlowColor2 = new EditBox(this.font, panelX + 85, panelY + 50, 44, 14, Component.literal("HEX2"));
        this.boxGlowColor2.setMaxLength(6);
        this.boxGlowColor2.setVisible(false);
        this.boxGlowColor2.setTextColor(0xE0E0E0);
        this.boxGlowColor2.setResponder(v -> {
            if (this.isSyncingColorBoxes) return;
            String clean = v.replace("#", "").trim().toUpperCase(Locale.ROOT);
            if (clean.matches("[0-9A-F]{6}")) {
                OrganizerConfig.setGlowColor2Hex(clean);
            }
        });
        this.addRenderableWidget(this.boxGlowColor2);
        syncColorBoxesFromConfig();

        this.settingsButton = new SettingsToggleButton(panelX + 110, panelY + 12, this.settingsOpen, b -> {
            this.settingsOpen = !this.settingsOpen;
            this.settingsButton.setOpen(this.settingsOpen);
            this.searchBox.setVisible(!this.settingsOpen);
            if (this.settingsOpen) {
                this.searchBox.setFocused(false);
            } else {
                this.boxGlowColor1.setVisible(false);
                this.boxGlowColor2.setVisible(false);
                this.boxGlowColor1.setFocused(false);
                this.boxGlowColor2.setFocused(false);
            }
            this.scrollAmount = 0.0f;
            updateFilteredEntries();
        });
        this.addRenderableWidget(this.settingsButton);

        updateFilteredEntries();
    }

    private void syncColorBoxesFromConfig() {
        this.isSyncingColorBoxes = true;
        if (this.boxGlowColor1 != null && !this.boxGlowColor1.isFocused()) {
            this.boxGlowColor1.setValue(OrganizerConfig.getGlowColorHex());
        }
        if (this.boxGlowColor2 != null && !this.boxGlowColor2.isFocused()) {
            this.boxGlowColor2.setValue(OrganizerConfig.getGlowColor2Hex());
        }
        this.isSyncingColorBoxes = false;
    }

    private void updateFilteredEntries() {
        String query = this.searchBox != null ? this.searchBox.getValue().trim().toLowerCase(Locale.ROOT) : "";
        this.filteredEntries.clear();

        for (OrganizerEntry entry : OrganizerAPI.getVisibleEntries()) {
            if (query.isEmpty()) {
                this.filteredEntries.add(entry);
                continue;
            }
            String title = entry.getTitle().getString().toLowerCase(Locale.ROOT);
            String id = entry.getId().toLowerCase(Locale.ROOT);
            if (title.contains(query) || id.contains(query)) {
                this.filteredEntries.add(entry);
            }
        }

        boolean liftNew = OrganizerConfig.isLiftNotifications();
        this.filteredEntries.sort(
                Comparator.comparing((OrganizerEntry e) -> !OrganizerConfig.isEntryPinned(e.getId()))
                        .thenComparing(e -> !(liftNew && OrganizerAPI.hasEntryActiveGlow(e)))
                        .thenComparingInt(OrganizerEntry::getOrder)
        );
    }

    private int getSettingsRowCount() {
        return 11 + OrganizerAPI.getAllEntries().size();
    }

    private int getTotalContentHeight() {
        if (this.settingsOpen) {
            return getSettingsRowCount() * SETTINGS_ROW_HEIGHT;
        }
        if (this.filteredEntries.isEmpty()) return 0;
        if (OrganizerConfig.getViewMode() == OrganizerConfig.ViewMode.LIST) {
            return this.filteredEntries.size() * LIST_ROW_HEIGHT;
        } else {
            int rows = (this.filteredEntries.size() + GRID_COLS - 1) / GRID_COLS;
            return rows * GRID_ROW_HEIGHT;
        }
    }

    private int getMaxScroll() {
        return Math.max(0, getTotalContentHeight() - CONTENT_HEIGHT);
    }

    private void renderEntryButtonIcon(GuiGraphics guiGraphics, OrganizerEntry entry, int x, int y, boolean hovered) {
        if (entry.hasButtonIcon()) {
            ResourceLocation res = hovered ? entry.getButtonHighlighted() : entry.getButtonNormal();
            if (entry.isButtonUseSprite()) {
                guiGraphics.blitSprite(res, x, y, BTN_W, BTN_H);
            } else {
                guiGraphics.blit(res, x, y, 0, 0, BTN_W, BTN_H, BTN_W, BTN_H);
            }
        } else {
            guiGraphics.fill(x, y, x + BTN_W, y + BTN_H, hovered ? 0xFF6A7D9E : 0xFF555555);
            guiGraphics.renderOutline(x, y, BTN_W, BTN_H, hovered ? 0xFFFFFFFF : 0xFF282828);
            ResourceLocation customTex = entry.getIconTexture();
            if (customTex != null) {
                guiGraphics.blit(customTex, x + 2, y + 1, 0, 0, 16, 16, 16, 16);
            } else {
                guiGraphics.renderFakeItem(entry.getIconItem(), x + 2, y + 1);
            }
        }

        if (OrganizerAPI.hasEntryActiveGlow(entry)) {
            OrganizerClientHandler.renderXpShimmerOutline(guiGraphics, x, y, BTN_W, BTN_H,
                    OrganizerConfig.getGlowColorRgb(), OrganizerConfig.getGlowColor2Rgb());
        }
    }

    private void renderMiniIcon(GuiGraphics guiGraphics, OrganizerEntry entry, int x, int y) {
        if (entry.hasButtonIcon()) {
            guiGraphics.pose().pushPose();
            guiGraphics.pose().translate(x, y + 1, 0);
            guiGraphics.pose().scale(0.75f, 0.75f, 1.0f);
            if (entry.isButtonUseSprite()) {
                guiGraphics.blitSprite(entry.getButtonNormal(), 0, 0, BTN_W, BTN_H);
            } else {
                guiGraphics.blit(entry.getButtonNormal(), 0, 0, 0, 0, BTN_W, BTN_H, BTN_W, BTN_H);
            }
            guiGraphics.pose().popPose();
        } else if (entry.getIconTexture() != null) {
            guiGraphics.blit(entry.getIconTexture(), x, y, 0, 0, 14, 14, 14, 14);
        } else {
            guiGraphics.pose().pushPose();
            guiGraphics.pose().translate(x, y, 0);
            guiGraphics.pose().scale(0.875f, 0.875f, 1.0f);
            guiGraphics.renderFakeItem(entry.getIconItem(), 0, 0);
            guiGraphics.pose().popPose();
        }
    }

    private String truncateText(String text, int maxW) {
        if (this.font.width(text) <= maxW) return text;
        while (!text.isEmpty() && this.font.width(text + "..") > maxW) {
            text = text.substring(0, text.length() - 1);
        }
        return text + "..";
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        int i = this.leftPos;
        int j = this.topPos;
        int panelX = i - 149;
        int panelY = j;

        if (this.boxGlowColor1 != null) this.boxGlowColor1.setVisible(false);
        if (this.boxGlowColor2 != null) this.boxGlowColor2.setVisible(false);

        guiGraphics.blit(INVENTORY_LOCATION, i, j, 0, 0, this.imageWidth, this.imageHeight);
        guiGraphics.blit(RECIPE_BOOK_LOCATION, panelX, panelY, 1, 1, PANEL_WIDTH, PANEL_HEIGHT, 256, 256);

        if (this.settingsOpen) {
            guiGraphics.fill(panelX + 8, panelY + 10, panelX + 108, panelY + 28, 0xFF373737);
            guiGraphics.drawString(this.font, Component.translatable("organizer580.settings.title"), panelX + 12, panelY + 16, 0xFFFFFF, false);
        }

        int listX = panelX + CONTENT_OFFSET_X;
        int listY = panelY + CONTENT_OFFSET_Y;
        int innerW = CONTENT_WIDTH - 6;

        int totalH = getTotalContentHeight();
        int maxScroll = getMaxScroll();
        this.scrollAmount = Math.clamp(this.scrollAmount, 0.0f, maxScroll);

        guiGraphics.enableScissor(listX, listY, listX + innerW, listY + CONTENT_HEIGHT);

        if (this.settingsOpen) {
            renderSettingsContent(guiGraphics, listX, listY, innerW, mouseX, mouseY);
        } else {
            renderMainEntriesContent(guiGraphics, listX, listY, innerW, mouseX, mouseY);
        }

        guiGraphics.disableScissor();

        if (maxScroll > 0) {
            int sbX = listX + CONTENT_WIDTH - 4;
            int thumbH = Math.max(12, (int) ((float) CONTENT_HEIGHT / totalH * CONTENT_HEIGHT));
            int thumbY = listY + (int) ((this.scrollAmount / maxScroll) * (CONTENT_HEIGHT - thumbH));
            guiGraphics.fill(sbX, listY, sbX + 3, listY + CONTENT_HEIGHT, 0x55000000);
            guiGraphics.fill(sbX, thumbY, sbX + 3, thumbY + thumbH, 0xFFBBBBBB);
        }

        if (this.minecraft != null && this.minecraft.player != null) {
            int charMinX = i + 26;
            int charMaxX = i + 75;
            int charMinY = j + 8;
            int charMaxY = j + 78;

            int clampedMouseX = Math.max(charMinX - 80, Math.min(charMaxX + 80, mouseX));
            int clampedMouseY = Math.max(charMinY - 80, Math.min(charMaxY + 80, mouseY));

            InventoryScreen.renderEntityInInventoryFollowsMouse(
                    guiGraphics, charMinX, charMinY, charMaxX, charMaxY,
                    30, 0.0625F, clampedMouseX, clampedMouseY, this.minecraft.player
            );
            guiGraphics.flush();
            GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
        }
    }

    private void renderMainEntriesContent(GuiGraphics guiGraphics, int listX, int listY, int innerW, int mouseX, int mouseY) {
        if (this.filteredEntries.isEmpty()) {
            guiGraphics.drawCenteredString(this.font, Component.translatable("organizer580.empty"),
                    listX + innerW / 2, listY + CONTENT_HEIGHT / 2 - 4, 0x888888);
            return;
        }

        if (OrganizerConfig.getViewMode() == OrganizerConfig.ViewMode.LIST) {
            for (int idx = 0; idx < this.filteredEntries.size(); idx++) {
                OrganizerEntry entry = this.filteredEntries.get(idx);
                int rowY = listY + idx * LIST_ROW_HEIGHT - (int) this.scrollAmount;
                if (rowY + LIST_ROW_HEIGHT < listY || rowY > listY + CONTENT_HEIGHT) continue;

                boolean hovered = mouseX >= listX && mouseX < listX + innerW
                        && mouseY >= Math.max(listY, rowY) && mouseY < Math.min(listY + CONTENT_HEIGHT, rowY + LIST_ROW_HEIGHT - 1);

                int bg = hovered ? 0x33FFFFFF : ((idx % 2 == 0) ? 0x1E000000 : 0x10000000);
                guiGraphics.fill(listX, rowY, listX + innerW, rowY + LIST_ROW_HEIGHT - 2, bg);
                guiGraphics.fill(listX, rowY + LIST_ROW_HEIGHT - 1, listX + innerW, rowY + LIST_ROW_HEIGHT, 0xFF262626);

                renderEntryButtonIcon(guiGraphics, entry, listX + 3, rowY + 2, hovered);

                int rightLimit = listX + innerW - 3;
                int badge = entry.getBadgeCount();
                if (badge > 0) {
                    String badgeStr = String.valueOf(badge);
                    int bw = this.font.width(badgeStr) + 4;
                    int bx = rightLimit - bw;
                    guiGraphics.fill(bx, rowY + 6, bx + bw, rowY + 16, 0xFFCC7700);
                    guiGraphics.drawString(this.font, badgeStr, bx + 2, rowY + 7, 0xFFFFFF, false);
                    rightLimit = bx - 3;
                }

                if (OrganizerConfig.isEntryPinned(entry.getId())) {
                    String star = "★";
                    int sw = this.font.width(star);
                    guiGraphics.drawString(this.font, star, rightLimit - sw, rowY + 7, 0xFFDD44, false);
                    rightLimit -= (sw + 3);
                }

                int maxNameW = Math.max(16, rightLimit - (listX + 27));
                String name = truncateText(entry.getTitle().getString(), maxNameW);
                guiGraphics.drawString(this.font, name, listX + 27, rowY + 7, hovered ? 0xFFFF88 : 0xFFFFFF, false);
            }
        } else {
            int gridTotalW = GRID_COLS * BTN_W + (GRID_COLS - 1) * GRID_GAP;
            int gridStartX = listX + (innerW - gridTotalW) / 2;
            int totalRows = (this.filteredEntries.size() + GRID_COLS - 1) / GRID_COLS;

            for (int row = 0; row < totalRows; row++) {
                int rowY = listY + row * GRID_ROW_HEIGHT - (int) this.scrollAmount;
                if (rowY + GRID_ROW_HEIGHT < listY || rowY > listY + CONTENT_HEIGHT) continue;

                int bg = (row % 2 == 0) ? 0x1E000000 : 0x10000000;
                guiGraphics.fill(listX, rowY, listX + innerW, rowY + GRID_ROW_HEIGHT - 2, bg);
                guiGraphics.fill(listX, rowY + GRID_ROW_HEIGHT - 1, listX + innerW, rowY + GRID_ROW_HEIGHT, 0xFF262626);
            }

            for (int idx = 0; idx < this.filteredEntries.size(); idx++) {
                OrganizerEntry entry = this.filteredEntries.get(idx);
                int col = idx % GRID_COLS;
                int row = idx / GRID_COLS;
                int cx = gridStartX + col * (BTN_W + GRID_GAP);
                int cy = listY + 2 + row * GRID_ROW_HEIGHT - (int) this.scrollAmount;

                if (cy + BTN_H + 2 < listY || cy - 2 > listY + CONTENT_HEIGHT) continue;

                boolean hovered = mouseX >= cx && mouseX < cx + BTN_W
                        && mouseY >= Math.max(listY, cy) && mouseY < Math.min(listY + CONTENT_HEIGHT, cy + BTN_H);

                renderEntryButtonIcon(guiGraphics, entry, cx, cy, hovered);

                if (OrganizerConfig.isEntryPinned(entry.getId())) {
                    guiGraphics.pose().pushPose();
                    guiGraphics.pose().translate(0.0f, 0.0f, 200.0f);
                    guiGraphics.drawString(this.font, "★", cx - 1, cy - 2, 0xFFDD44, true);
                    guiGraphics.pose().popPose();
                }

                int badge = entry.getBadgeCount();
                if (badge > 0) {
                    String badgeStr = badge > 99 ? "99+" : String.valueOf(badge);
                    int bw = this.font.width(badgeStr);
                    guiGraphics.pose().pushPose();
                    guiGraphics.pose().translate(0.0f, 0.0f, 200.0f);
                    guiGraphics.drawString(this.font, badgeStr, cx + BTN_W - bw + 1, cy + BTN_H - 7, 0xFFCC44, true);
                    guiGraphics.pose().popPose();
                }
            }
        }
    }

    private int getReadableColor(int rgb1, int rgb2) {
        int r1 = (rgb1 >>> 16) & 0xFF, g1 = (rgb1 >>> 8) & 0xFF, b1 = rgb1 & 0xFF;
        if ((r1 * 299 + g1 * 587 + b1 * 114) / 1000 >= 75) return rgb1;
        int r2 = (rgb2 >>> 16) & 0xFF, g2 = (rgb2 >>> 8) & 0xFF, b2 = rgb2 & 0xFF;
        if ((r2 * 299 + g2 * 587 + b2 * 114) / 1000 >= 75) return rgb2;
        return 0xDDDDDD;
    }

    private void renderSettingsContent(GuiGraphics guiGraphics, int listX, int listY, int innerW, int mouseX, int mouseY) {
        List<OrganizerEntry> allEntries = OrganizerAPI.getAllEntries();
        int totalRows = 11 + allEntries.size();

        for (int row = 0; row < totalRows; row++) {
            int ry = listY + row * SETTINGS_ROW_HEIGHT - (int) this.scrollAmount;
            if (ry + SETTINGS_ROW_HEIGHT < listY || ry > listY + CONTENT_HEIGHT) continue;

            boolean hovRow = mouseX >= listX && mouseX < listX + innerW
                    && mouseY >= Math.max(listY, ry) && mouseY < Math.min(listY + CONTENT_HEIGHT, ry + SETTINGS_ROW_HEIGHT - 1);

            if (row == 10) {
                guiGraphics.drawString(this.font, Component.translatable("organizer580.settings.entries_header"),
                        listX + 2, ry + 5, 0xFFAA00, false);
                guiGraphics.fill(listX, ry + SETTINGS_ROW_HEIGHT - 1, listX + innerW, ry + SETTINGS_ROW_HEIGHT, 0xFF555555);
                continue;
            }

            int bg = hovRow ? 0x2EFFFFFF : ((row % 2 == 0) ? 0x1A000000 : 0x0E000000);
            guiGraphics.fill(listX, ry, listX + innerW, ry + SETTINGS_ROW_HEIGHT - 1, bg);

            if (row == 0) {
                String modeVal = OrganizerConfig.getViewMode() == OrganizerConfig.ViewMode.LIST
                        ? I18n.get("organizer580.settings.view_list")
                        : I18n.get("organizer580.settings.view_grid");
                drawKeyValueRow(guiGraphics, listX, ry, innerW, I18n.get("organizer580.settings.view_mode"), modeVal, 0x55FFFF);
            } else if (row == 1) {
                boolean rbInside = OrganizerConfig.isRecipeBookInOrganizer();
                boolean customPos = !rbInside || OrganizerConfig.isCustomButtonPos();
                String val = I18n.get(customPos ? "organizer580.settings.on" : "organizer580.settings.off");
                int lblCol = rbInside ? 0xDDDDDD : 0x666666;
                int valCol = rbInside ? (customPos ? 0x55FF55 : 0xFF6666) : 0x55AA55;
                guiGraphics.drawString(this.font, I18n.get("organizer580.settings.custom_pos"), listX + 3, ry + 5, lblCol, false);
                guiGraphics.drawString(this.font, val, listX + innerW - this.font.width(val) - 3, ry + 5, valCol, false);
            } else if (row == 2 || row == 3) {
                boolean active = !OrganizerConfig.isRecipeBookInOrganizer() || OrganizerConfig.isCustomButtonPos();
                boolean isX = (row == 2);
                int val = active ? (isX ? OrganizerConfig.getButtonOffsetX() : OrganizerConfig.getButtonOffsetY()) : (isX ? 104 : 61);
                int labelColor = active ? 0xDDDDDD : 0x666666;
                guiGraphics.drawString(this.font, isX ? "X:" : "Y:", listX + 3, ry + 5, labelColor, false);

                int resetX = listX + innerW - 13;
                int plusX = resetX - 14;
                int valX = plusX - 28;
                int minusX = valX - 14;

                drawMiniButton(guiGraphics, minusX, ry + 2, 12, 13, "-", active, hovRow && mouseX >= minusX && mouseX < minusX + 12);
                guiGraphics.drawCenteredString(this.font, String.valueOf(val), valX + 14, ry + 5, active ? 0xFFFFFF : 0x777777);
                drawMiniButton(guiGraphics, plusX, ry + 2, 12, 13, "+", active, hovRow && mouseX >= plusX && mouseX < plusX + 12);
                drawMiniButton(guiGraphics, resetX, ry + 2, 12, 13, "↺", active, hovRow && mouseX >= resetX && mouseX < resetX + 12);
            } else if (row == 4) {
                drawBoolRow(guiGraphics, listX, ry, innerW, I18n.get("organizer580.settings.org_glow"), OrganizerConfig.isOrganizerGlowEnabled());
            } else if (row == 5) {
                boolean rounded = OrganizerConfig.isGlowRoundedCorners();
                String val = I18n.get(rounded ? "organizer580.settings.corners_rounded" : "organizer580.settings.corners_full");
                drawKeyValueRow(guiGraphics, listX, ry, innerW, I18n.get("organizer580.settings.corners"), val, rounded ? 0x55FFFF : 0xFFAA00);
            } else if (row == 6) {
                int rgb1 = OrganizerConfig.getGlowColorRgb();
                int rgb2 = OrganizerConfig.getGlowColor2Rgb();
                guiGraphics.drawString(this.font, I18n.get("organizer580.settings.glow_color"), listX + 3, ry + 5, 0xDDDDDD, false);
                String key = OrganizerConfig.getGlowColorTranslationKey();
                String colorName = key != null ? I18n.get(key) : I18n.get("organizer580.settings.color_custom");

                int sw2X = listX + innerW - 12;
                int sw1X = sw2X - 12;
                guiGraphics.fill(sw1X, ry + 3, sw1X + 10, ry + 14, 0xFF000000 | rgb1);
                guiGraphics.renderOutline(sw1X, ry + 3, 10, 11, 0xFFFFFFFF);
                guiGraphics.fill(sw2X, ry + 3, sw2X + 10, ry + 14, 0xFF000000 | rgb2);
                guiGraphics.renderOutline(sw2X, ry + 3, 10, 11, 0xFFFFFFFF);

                int nameW = this.font.width(colorName);
                guiGraphics.drawString(this.font, colorName, sw1X - nameW - 4, ry + 5, getReadableColor(rgb1, rgb2), false);
            } else if (row == 7) {
                boolean fitsVertically = (ry >= listY && ry + 15 <= listY + CONTENT_HEIGHT);
                int rgb1 = OrganizerConfig.getGlowColorRgb();
                int rgb2 = OrganizerConfig.getGlowColor2Rgb();

                guiGraphics.fill(listX + 1, ry + 2, listX + 10, ry + 15, 0xFF000000 | rgb1);
                guiGraphics.renderOutline(listX + 1, ry + 2, 9, 13, 0xFFFFFFFF);

                guiGraphics.drawString(this.font, "→", listX + 57, ry + 4, 0xAAAAAA, false);

                guiGraphics.fill(listX + 65, ry + 2, listX + 74, ry + 15, 0xFF000000 | rgb2);
                guiGraphics.renderOutline(listX + 65, ry + 2, 9, 13, 0xFFFFFFFF);

                if (this.boxGlowColor1 != null && this.boxGlowColor2 != null) {
                    this.boxGlowColor1.setX(listX + 11);
                    this.boxGlowColor1.setY(ry + 2);
                    this.boxGlowColor1.setVisible(fitsVertically);

                    this.boxGlowColor2.setX(listX + 75);
                    this.boxGlowColor2.setY(ry + 2);
                    this.boxGlowColor2.setVisible(fitsVertically);
                }
            } else if (row == 8) {
                drawBoolRow(guiGraphics, listX, ry, innerW, I18n.get("organizer580.settings.lift_new"), OrganizerConfig.isLiftNotifications());
            } else if (row == 9) {
                drawBoolRow(guiGraphics, listX, ry, innerW, I18n.get("organizer580.settings.detailed_tip"), OrganizerConfig.isDetailedTooltips());
            } else {
                int entryIdx = row - 11;
                if (entryIdx >= 0 && entryIdx < allEntries.size()) {
                    OrganizerEntry e = allEntries.get(entryIdx);
                    renderMiniIcon(guiGraphics, e, listX + 2, ry + 1);

                    boolean enabled = OrganizerConfig.isEntryEnabled(e.getId());
                    boolean glowOn = OrganizerConfig.isEntryGlowEnabled(e.getId());
                    boolean pinned = OrganizerConfig.isEntryPinned(e.getId());

                    int chipEnX = listX + innerW - 13;
                    int chipGlX = chipEnX - 13;
                    int chipPinX = chipGlX - 13;

                    drawMiniChip(guiGraphics, chipPinX, ry + 2, "★", pinned ? 0xFFDD44 : 0x555555, pinned, hovRow && mouseX >= chipPinX && mouseX < chipPinX + 12);
                    drawMiniChip(guiGraphics, chipGlX, ry + 2, "✦", glowOn ? OrganizerConfig.getGlowColorRgb() : 0x555555, glowOn, hovRow && mouseX >= chipGlX && mouseX < chipGlX + 12);
                    drawMiniChip(guiGraphics, chipEnX, ry + 2, enabled ? "✓" : "✕", enabled ? 0x55FF55 : 0xFF5555, enabled, hovRow && mouseX >= chipEnX && mouseX < chipEnX + 12);

                    int maxNameW = Math.max(16, chipPinX - (listX + 20));
                    String name = truncateText(e.getTitle().getString(), maxNameW);
                    guiGraphics.drawString(this.font, name, listX + 19, ry + 5, enabled ? 0xFFFFFF : 0x777777, false);
                }
            }
        }
    }

    private void drawKeyValueRow(GuiGraphics guiGraphics, int x, int y, int w, String label, String val, int valColor) {
        guiGraphics.drawString(this.font, label, x + 3, y + 5, 0xDDDDDD, false);
        int vw = this.font.width(val);
        guiGraphics.drawString(this.font, val, x + w - vw - 3, y + 5, valColor, false);
    }

    private void drawBoolRow(GuiGraphics guiGraphics, int x, int y, int w, String label, boolean on) {
        String val = I18n.get(on ? "organizer580.settings.on" : "organizer580.settings.off");
        drawKeyValueRow(guiGraphics, x, y, w, label, val, on ? 0x55FF55 : 0xFF6666);
    }

    private void drawMiniButton(GuiGraphics guiGraphics, int x, int y, int w, int h, String txt, boolean active, boolean hovered) {
        int bg = !active ? 0xFF2B2B2B : (hovered ? 0xFF607090 : 0xFF444444);
        guiGraphics.fill(x, y, x + w, y + h, bg);
        guiGraphics.renderOutline(x, y, w, h, active ? 0xFF888888 : 0xFF333333);
        guiGraphics.drawCenteredString(this.font, txt, x + w / 2, y + 3, active ? 0xFFFFFF : 0x666666);
    }

    private void drawMiniChip(GuiGraphics guiGraphics, int x, int y, String symbol, int textColor, boolean activeState, boolean hovered) {
        int bg = hovered ? 0xFF555555 : (activeState ? 0xFF353535 : 0xFF232323);
        guiGraphics.fill(x, y, x + 12, y + 13, bg);
        guiGraphics.renderOutline(x, y, 12, 13, hovered ? 0xFFFFFFFF : (activeState ? 0xFF666666 : 0xFF383838));
        guiGraphics.drawCenteredString(this.font, symbol, x + 6, y + 3, textColor);
    }

    private OrganizerEntry findEntryAt(double mouseX, double mouseY) {
        if (this.settingsOpen) return null;
        int panelX = this.leftPos - 149;
        int panelY = this.topPos;
        int listX = panelX + CONTENT_OFFSET_X;
        int listY = panelY + CONTENT_OFFSET_Y;
        int innerW = CONTENT_WIDTH - 6;

        if (mouseX < listX || mouseX >= listX + innerW || mouseY < listY || mouseY >= listY + CONTENT_HEIGHT) {
            return null;
        }

        if (OrganizerConfig.getViewMode() == OrganizerConfig.ViewMode.LIST) {
            int idx = (int) ((mouseY - listY + this.scrollAmount) / LIST_ROW_HEIGHT);
            if (idx >= 0 && idx < this.filteredEntries.size()) {
                return this.filteredEntries.get(idx);
            }
        } else {
            int gridTotalW = GRID_COLS * BTN_W + (GRID_COLS - 1) * GRID_GAP;
            int gridStartX = listX + (innerW - gridTotalW) / 2;
            int stepX = BTN_W + GRID_GAP;

            int relX = (int) (mouseX - gridStartX);
            int relY = (int) (mouseY - listY + this.scrollAmount);
            if (relX < 0 || relY < 0) return null;

            int col = relX / stepX;
            int row = relY / GRID_ROW_HEIGHT;
            int inRowY = relY % GRID_ROW_HEIGHT;
            if (col < 0 || col >= GRID_COLS) return null;
            if ((relX % stepX) >= BTN_W || inRowY < 2 || inRowY >= 2 + BTN_H) return null;

            int idx = row * GRID_COLS + col;
            if (idx >= 0 && idx < this.filteredEntries.size()) {
                return this.filteredEntries.get(idx);
            }
        }
        return null;
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        this.renderTooltip(guiGraphics, mouseX, mouseY);

        if (this.settingsOpen) {
            renderSettingsTooltip(guiGraphics, mouseX, mouseY);
            return;
        }

        OrganizerEntry hovered = findEntryAt(mouseX, mouseY);
        if (hovered != null) {
            List<Component> tooltip = new ArrayList<>();
            Component title = hovered.getTitle();
            if (OrganizerConfig.isEntryPinned(hovered.getId())) {
                title = title.copy().append(Component.literal(" ★").withStyle(ChatFormatting.GOLD));
            }
            tooltip.add(title);

            if (OrganizerConfig.isDetailedTooltips()) {
                tooltip.addAll(hovered.getExtraTooltip());
            }

            if (this.minecraft != null && this.minecraft.options.advancedItemTooltips) {
                tooltip.add(Component.literal(hovered.getId()).withStyle(ChatFormatting.DARK_GRAY));
            }
            guiGraphics.renderComponentTooltip(this.font, tooltip, mouseX, mouseY);
        }
    }

    private void renderColorPreviewTooltip(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        int rgb1 = OrganizerConfig.getGlowColorRgb();
        int rgb2 = OrganizerConfig.getGlowColor2Rgb();
        String title = I18n.get("organizer580.settings.color_preview_title");
        String hexText = "#" + OrganizerConfig.getGlowColorHex() + " → #" + OrganizerConfig.getGlowColor2Hex();
        String hintText = I18n.get("organizer580.settings.color_preview_hint");

        int w = Math.max(132, Math.max(this.font.width(title), Math.max(this.font.width(hintText), 32 + this.font.width(hexText))) + 14);
        int h = 55;
        int tx = Math.min(this.width - w - 4, mouseX + 10);
        int ty = Math.max(4, Math.min(this.height - h - 4, mouseY - 14));

        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(0.0f, 0.0f, 400.0f);

        guiGraphics.fill(tx, ty + 1, tx + w, ty + h - 1, 0xF0100010);
        guiGraphics.fill(tx + 1, ty, tx + w - 1, ty + h, 0xF0100010);
        guiGraphics.fill(tx + 1, ty + 1, tx + w - 1, ty + 2, 0x505000FF);
        guiGraphics.fill(tx + 1, ty + h - 2, tx + w - 1, ty + h - 1, 0x5028007F);
        guiGraphics.fill(tx + 1, ty + 2, tx + 2, ty + h - 2, 0x505000FF);
        guiGraphics.fill(tx + w - 2, ty + 2, tx + w - 1, ty + h - 2, 0x505000FF);

        guiGraphics.drawString(this.font, title, tx + 6, ty + 5, 0xFFFFFF, true);

        int btnX = tx + 8;
        int btnY = ty + 18;
        guiGraphics.blitSprite(RECIPE_BUTTON_NORMAL, btnX, btnY, BTN_W, BTN_H);
        OrganizerClientHandler.renderXpShimmerOutline(guiGraphics, btnX, btnY, BTN_W, BTN_H, rgb1, rgb2);

        guiGraphics.drawString(this.font, hexText, btnX + 26, btnY + 5, 0xDDDDDD, true);
        guiGraphics.drawString(this.font, hintText, tx + 6, ty + 42, 0x888888, true);

        guiGraphics.pose().popPose();
    }

    private void renderSettingsTooltip(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        int panelX = this.leftPos - 149;
        int panelY = this.topPos;
        int listX = panelX + CONTENT_OFFSET_X;
        int listY = panelY + CONTENT_OFFSET_Y;
        int innerW = CONTENT_WIDTH - 6;

        if (mouseX < listX || mouseX >= listX + innerW || mouseY < listY || mouseY >= listY + CONTENT_HEIGHT) {
            return;
        }

        int row = (int) ((mouseY - listY + this.scrollAmount) / SETTINGS_ROW_HEIGHT);
        List<OrganizerEntry> allEntries = OrganizerAPI.getAllEntries();
        if (row == 1) {
            guiGraphics.renderTooltip(this.font, Component.translatable("organizer580.settings.custom_pos_tooltip"), mouseX, mouseY);
        } else if (row == 2 || row == 3) {
            if (!OrganizerConfig.isRecipeBookInOrganizer() || OrganizerConfig.isCustomButtonPos()) {
                List<Component> lines = List.of(
                        Component.translatable("organizer580.settings.pos_tooltip_title"),
                        Component.translatable("organizer580.settings.pos_tooltip_hint").withStyle(ChatFormatting.GRAY)
                );
                guiGraphics.renderComponentTooltip(this.font, lines, mouseX, mouseY);
            } else {
                guiGraphics.renderTooltip(this.font, Component.translatable("organizer580.settings.pos_disabled_tooltip"), mouseX, mouseY);
            }
        } else if (row == 6) {
            renderColorPreviewTooltip(guiGraphics, mouseX, mouseY);
        } else if (row == 7) {
            List<Component> lines = List.of(
                    Component.translatable("organizer580.settings.hex_tooltip_title"),
                    Component.translatable("organizer580.settings.hex_tooltip_hint").withStyle(ChatFormatting.GRAY)
            );
            guiGraphics.renderComponentTooltip(this.font, lines, mouseX, mouseY);
        } else if (row >= 11 && row < 11 + allEntries.size()) {
            OrganizerEntry e = allEntries.get(row - 11);
            int chipEnX = listX + innerW - 13;
            int chipGlX = chipEnX - 13;
            int chipPinX = chipGlX - 13;

            if (mouseX >= chipPinX && mouseX < chipPinX + 12) {
                guiGraphics.renderTooltip(this.font, Component.translatable("organizer580.settings.chip_pin"), mouseX, mouseY);
            } else if (mouseX >= chipGlX && mouseX < chipGlX + 12) {
                guiGraphics.renderTooltip(this.font, Component.translatable("organizer580.settings.chip_glow"), mouseX, mouseY);
            } else if (mouseX >= chipEnX && mouseX < chipEnX + 12) {
                guiGraphics.renderTooltip(this.font, Component.translatable("organizer580.settings.chip_enable"), mouseX, mouseY);
            } else {
                List<Component> lines = new ArrayList<>();
                lines.add(e.getTitle());
                if (this.minecraft != null && this.minecraft.options.advancedItemTooltips) {
                    lines.add(Component.literal(e.getId()).withStyle(ChatFormatting.DARK_GRAY));
                }
                guiGraphics.renderComponentTooltip(this.font, lines, mouseX, mouseY);
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int panelX = this.leftPos - 149;
        int panelY = this.topPos;
        int listX = panelX + CONTENT_OFFSET_X;
        int listY = panelY + CONTENT_OFFSET_Y;
        int innerW = CONTENT_WIDTH - 6;
        int sbX = listX + CONTENT_WIDTH - 4;

        if (button == 0 && getMaxScroll() > 0
                && mouseX >= sbX - 2 && mouseX <= sbX + 5
                && mouseY >= listY && mouseY <= listY + CONTENT_HEIGHT) {
            if (this.searchBox != null) this.searchBox.setFocused(false);
            if (this.boxGlowColor1 != null) this.boxGlowColor1.setFocused(false);
            if (this.boxGlowColor2 != null) this.boxGlowColor2.setFocused(false);
            this.isDraggingScrollbar = true;
            updateScrollFromDrag(mouseY, listY);
            return true;
        }

        if (this.settingsOpen) {
            if ((button == 0 || button == 1)
                    && mouseX >= listX && mouseX < listX + innerW
                    && mouseY >= listY && mouseY < listY + CONTENT_HEIGHT) {
                int row = (int) ((mouseY - listY + this.scrollAmount) / SETTINGS_ROW_HEIGHT);
                if (row != 7 && handleSettingsRowClick(row, listX, innerW, mouseX, button)) {
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    return true;
                }
            }
        } else {
            OrganizerEntry clicked = findEntryAt(mouseX, mouseY);
            if (clicked != null) {
                if (this.searchBox != null) this.searchBox.setFocused(false);
                if (button == 0) {
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    OrganizerClientHandler.acknowledgeEntry(clicked);
                    OrganizerClientHandler.setOrganizerOpenState(false);
                    clicked.executeClick();
                    return true;
                } else if (button == 1) {
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.2F));
                    boolean pinned = OrganizerConfig.isEntryPinned(clicked.getId());
                    OrganizerConfig.setEntryPinned(clicked.getId(), !pinned);
                    updateFilteredEntries();
                    return true;
                }
            }
        }

        boolean handled = super.mouseClicked(mouseX, mouseY, button);
        if (this.searchBox != null && !this.searchBox.isMouseOver(mouseX, mouseY)) {
            this.searchBox.setFocused(false);
        }
        if (this.boxGlowColor1 != null && !this.boxGlowColor1.isMouseOver(mouseX, mouseY)) {
            this.boxGlowColor1.setFocused(false);
        }
        if (this.boxGlowColor2 != null && !this.boxGlowColor2.isMouseOver(mouseX, mouseY)) {
            this.boxGlowColor2.setFocused(false);
        }
        return handled;
    }

    private boolean handleSettingsRowClick(int row, int listX, int innerW, double mouseX, int button) {
        if (row == 0 && button == 0) {
            OrganizerConfig.ViewMode next = (OrganizerConfig.getViewMode() == OrganizerConfig.ViewMode.LIST)
                    ? OrganizerConfig.ViewMode.GRID
                    : OrganizerConfig.ViewMode.LIST;
            OrganizerConfig.setViewMode(next);
            return true;
        }
        if (row == 1 && button == 0) {
            if (!OrganizerConfig.isRecipeBookInOrganizer()) return false;
            OrganizerConfig.setCustomButtonPos(!OrganizerConfig.isCustomButtonPos());
            return true;
        }
        if ((row == 2 || row == 3) && button == 0) {
            boolean rbInside = OrganizerConfig.isRecipeBookInOrganizer();
            if (rbInside && !OrganizerConfig.isCustomButtonPos()) return false;
            boolean isX = (row == 2);
            int step = hasShiftDown() ? 10 : 1;
            int resetX = listX + innerW - 13;
            int plusX = resetX - 14;
            int valX = plusX - 28;
            int minusX = valX - 14;

            if (mouseX >= minusX && mouseX < minusX + 12) {
                if (isX) OrganizerConfig.setButtonOffsetX(OrganizerConfig.getButtonOffsetX() - step);
                else OrganizerConfig.setButtonOffsetY(OrganizerConfig.getButtonOffsetY() - step);
                return true;
            } else if (mouseX >= plusX && mouseX < plusX + 12) {
                if (isX) OrganizerConfig.setButtonOffsetX(OrganizerConfig.getButtonOffsetX() + step);
                else OrganizerConfig.setButtonOffsetY(OrganizerConfig.getButtonOffsetY() + step);
                return true;
            } else if (mouseX >= resetX && mouseX < resetX + 12) {
                if (isX) OrganizerConfig.setButtonOffsetX(rbInside ? 104 : 126);
                else OrganizerConfig.setButtonOffsetY(61);
                return true;
            }
            return false;
        }
        if (row == 4 && button == 0) {
            OrganizerConfig.setOrganizerGlowEnabled(!OrganizerConfig.isOrganizerGlowEnabled());
            return true;
        }
        if (row == 5 && button == 0) {
            OrganizerConfig.setGlowRoundedCorners(!OrganizerConfig.isGlowRoundedCorners());
            return true;
        }
        if (row == 6) {
            OrganizerConfig.cycleGlowColor(button == 1 || hasShiftDown());
            syncColorBoxesFromConfig();
            return true;
        }
        if (row == 8 && button == 0) {
            OrganizerConfig.setLiftNotifications(!OrganizerConfig.isLiftNotifications());
            updateFilteredEntries();
            return true;
        }
        if (row == 9 && button == 0) {
            OrganizerConfig.setDetailedTooltips(!OrganizerConfig.isDetailedTooltips());
            return true;
        }

        List<OrganizerEntry> allEntries = OrganizerAPI.getAllEntries();
        int idx = row - 11;
        if (button == 0 && idx >= 0 && idx < allEntries.size()) {
            OrganizerEntry e = allEntries.get(idx);
            int chipEnX = listX + innerW - 13;
            int chipGlX = chipEnX - 13;
            int chipPinX = chipGlX - 13;

            if (mouseX >= chipPinX && mouseX < chipPinX + 12) {
                OrganizerConfig.setEntryPinned(e.getId(), !OrganizerConfig.isEntryPinned(e.getId()));
                updateFilteredEntries();
                return true;
            } else if (mouseX >= chipGlX && mouseX < chipGlX + 12) {
                OrganizerConfig.setEntryGlowEnabled(e.getId(), !OrganizerConfig.isEntryGlowEnabled(e.getId()));
                return true;
            } else if (mouseX >= chipEnX && mouseX < chipEnX + 12) {
                boolean wasRb = "minecraft:recipe_book".equalsIgnoreCase(e.getId());
                OrganizerConfig.setEntryEnabled(e.getId(), !OrganizerConfig.isEntryEnabled(e.getId()));
                if (wasRb) {
                    this.rebuildWidgets();
                } else {
                    updateFilteredEntries();
                }
                return true;
            }
        }
        return false;
    }

    private void updateScrollFromDrag(double mouseY, int listY) {
        int totalH = getTotalContentHeight();
        int maxScroll = getMaxScroll();
        if (maxScroll <= 0) {
            this.scrollAmount = 0.0f;
            return;
        }
        int thumbH = Math.max(12, (int) ((float) CONTENT_HEIGHT / totalH * CONTENT_HEIGHT));
        double norm = Math.clamp((mouseY - listY - thumbH / 2.0) / Math.max(1.0, CONTENT_HEIGHT - thumbH), 0.0, 1.0);
        this.scrollAmount = (float) (norm * maxScroll);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (this.isDraggingScrollbar && button == 0) {
            updateScrollFromDrag(mouseY, this.topPos + CONTENT_OFFSET_Y);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) {
            this.isDraggingScrollbar = false;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int panelX = this.leftPos - 149;
        int panelY = this.topPos;
        if (mouseX >= panelX && mouseX <= panelX + PANEL_WIDTH && mouseY >= panelY && mouseY <= panelY + PANEL_HEIGHT) {
            int maxScroll = getMaxScroll();
            if (maxScroll > 0) {
                this.scrollAmount = (float) Math.clamp(this.scrollAmount - scrollY * 14.0, 0.0, maxScroll);
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private EditBox getActiveFocusedBox() {
        if (!this.settingsOpen && this.searchBox != null && this.searchBox.isFocused()) return this.searchBox;
        if (this.settingsOpen && this.boxGlowColor1 != null && this.boxGlowColor1.isFocused()) return this.boxGlowColor1;
        if (this.settingsOpen && this.boxGlowColor2 != null && this.boxGlowColor2.isFocused()) return this.boxGlowColor2;
        return null;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        EditBox activeBox = getActiveFocusedBox();
        if (activeBox != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                activeBox.setFocused(false);
                return true;
            }
            if (this.minecraft != null && this.minecraft.options.keyInventory.matches(keyCode, scanCode)) {
                return true;
            }
            return activeBox.keyPressed(keyCode, scanCode, modifiers);
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        EditBox activeBox = getActiveFocusedBox();
        if (activeBox != null) {
            return activeBox.charTyped(codePoint, modifiers);
        }
        return super.charTyped(codePoint, modifiers);
    }
}