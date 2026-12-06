package ru.makses580.organizer580;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.ClientRecipeBook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.RecipeBookCategories;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.RecipeBookType;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;

@EventBusSubscriber(modid = Organizer580.MODID, value = Dist.CLIENT)
public class OrganizerClientHandler {

    public static final ResourceLocation BUTTON_TEXTURE = ResourceLocation.parse("organizer580:textures/gui/button_organizer.png");
    public static final ResourceLocation BUTTON_TEXTURE_HIGHLIGHTED = ResourceLocation.parse("organizer580:textures/gui/button_organizer_highlighted.png");

    private static boolean organizerOpenState = false;
    private static long lastRecipeCheckMs = 0L;
    private static int cachedUnseenRecipes = 0;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path SEEN_RECIPES_FILE = FMLPaths.CONFIGDIR.get().resolve(Organizer580.MODID).resolve("seen_recipes.json");
    private static final Path SEEN_ENTRIES_FILE = FMLPaths.CONFIGDIR.get().resolve(Organizer580.MODID).resolve("seen_entries.json");
    private static String loadedWorldKey = null;
    private static String loadedEntriesWorldKey = null;

    private static final Set<ResourceLocation> ACKNOWLEDGED_RECIPES = new HashSet<>();
    private static final Map<String, Integer> ACKNOWLEDGED_BADGES = new HashMap<>();
    private static final Set<String> ACKNOWLEDGED_NEW_ENTRIES = new HashSet<>();
    private static final Map<String, Boolean> LAST_RAW_HAS_NEW = new HashMap<>();

    public static boolean isOrganizerOpenState() {
        return organizerOpenState;
    }

    public static void setOrganizerOpenState(boolean open) {
        organizerOpenState = open;
    }

    public static void onClientSetup(final FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            OrganizerAPI.setOpenOrganizerHandler(OrganizerClientHandler::openOrganizerScreen);
            OrganizerAPI.setNotificationChecker(OrganizerClientHandler::hasUnacknowledgedNotification);

            OrganizerAPI.register(OrganizerEntry.builder("minecraft:recipe_book", Component.translatable("organizer580.entry.recipe_book"))
                    .buttonSprites(
                            ResourceLocation.parse("recipe_book/button"),
                            ResourceLocation.parse("recipe_book/button_highlighted")
                    )
                    .order(-1000)
                    .hasNew(() -> getUnseenCraftingRecipesCount() > 0)
                    .extraTooltip(() -> {
                        int unseen = getUnseenCraftingRecipesCount();
                        if (unseen > 0) {
                            return List.of(Component.translatable("organizer580.entry.recipe_book.new_recipes", unseen)
                                    .withStyle(ChatFormatting.GREEN));
                        }
                        return List.of();
                    })
                    .onClick(OrganizerClientHandler::openVanillaRecipeBook)
                    .build());
        });
    }

    private static String getCurrentWorldKey() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getSingleplayerServer() != null) {
            return "sp:" + mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).normalize().toAbsolutePath();
        }
        if (mc.getCurrentServer() != null && mc.getCurrentServer().ip != null) {
            return "mp:" + mc.getCurrentServer().ip;
        }
        return "default";
    }

    private static void ensureRecipesLoaded() {
        String key = getCurrentWorldKey();
        if (Objects.equals(key, loadedWorldKey)) return;
        loadedWorldKey = key;
        ACKNOWLEDGED_RECIPES.clear();

        File file = SEEN_RECIPES_FILE.toFile();
        if (!file.exists()) return;
        try (FileReader reader = new FileReader(file, StandardCharsets.UTF_8)) {
            JsonElement parsed = JsonParser.parseReader(reader);
            if (parsed != null && parsed.isJsonObject()) {
                JsonObject root = parsed.getAsJsonObject();
                if (root.has(key) && root.get(key).isJsonArray()) {
                    for (JsonElement elem : root.getAsJsonArray(key)) {
                        if (elem.isJsonPrimitive()) {
                            ResourceLocation loc = ResourceLocation.tryParse(elem.getAsString());
                            if (loc != null) {
                                ACKNOWLEDGED_RECIPES.add(loc);
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
    }

    private static void saveAcknowledgedRecipes() {
        String key = getCurrentWorldKey();
        loadedWorldKey = key;
        File file = SEEN_RECIPES_FILE.toFile();
        JsonObject root = new JsonObject();

        if (file.exists()) {
            try (FileReader reader = new FileReader(file, StandardCharsets.UTF_8)) {
                JsonElement parsed = JsonParser.parseReader(reader);
                if (parsed != null && parsed.isJsonObject()) {
                    root = parsed.getAsJsonObject();
                }
            } catch (Exception ignored) {}
        }

        JsonArray arr = new JsonArray();
        for (ResourceLocation loc : ACKNOWLEDGED_RECIPES) {
            arr.add(loc.toString());
        }
        root.add(key, arr);

        try {
            if (file.getParentFile() != null && !file.getParentFile().exists()) {
                file.getParentFile().mkdirs();
            }
            try (FileWriter writer = new FileWriter(file, StandardCharsets.UTF_8)) {
                GSON.toJson(root, writer);
            }
        } catch (Exception ignored) {}
    }

    public static int getUnseenCraftingRecipesCount() {
        long now = Util.getMillis();
        if (now - lastRecipeCheckMs < 250L) {
            return cachedUnseenRecipes;
        }
        lastRecipeCheckMs = now;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            cachedUnseenRecipes = 0;
            return 0;
        }

        ensureRecipesLoaded();
        ClientRecipeBook book = mc.player.getRecipeBook();
        int count = 0;
        List<RecipeCollection> collections = book.getCollection(RecipeBookCategories.CRAFTING_SEARCH);
        if (collections == null || collections.isEmpty()) {
            collections = book.getCollections();
        }
        for (RecipeCollection col : collections) {
            for (RecipeHolder<?> holder : col.getRecipes()) {
                if (book.willHighlight(holder) && !ACKNOWLEDGED_RECIPES.contains(holder.id())) {
                    count++;
                }
            }
        }
        cachedUnseenRecipes = count;
        return count;
    }

    public static void acknowledgeRecipeBook() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        ensureRecipesLoaded();
        ClientRecipeBook book = mc.player.getRecipeBook();
        List<RecipeCollection> collections = book.getCollection(RecipeBookCategories.CRAFTING_SEARCH);
        if (collections == null || collections.isEmpty()) {
            collections = book.getCollections();
        }
        for (RecipeCollection col : collections) {
            for (RecipeHolder<?> holder : col.getRecipes()) {
                if (book.willHighlight(holder)) {
                    ACKNOWLEDGED_RECIPES.add(holder.id());
                }
            }
        }
        saveAcknowledgedRecipes();
        lastRecipeCheckMs = 0L;
        cachedUnseenRecipes = 0;
    }

    private static void ensureEntriesLoaded() {
        String key = getCurrentWorldKey();
        if (Objects.equals(key, loadedEntriesWorldKey)) return;
        loadedEntriesWorldKey = key;
        ACKNOWLEDGED_NEW_ENTRIES.clear();
        ACKNOWLEDGED_BADGES.clear();

        File file = SEEN_ENTRIES_FILE.toFile();
        if (!file.exists()) return;
        try (FileReader reader = new FileReader(file, StandardCharsets.UTF_8)) {
            JsonElement parsed = JsonParser.parseReader(reader);
            if (parsed != null && parsed.isJsonObject()) {
                JsonObject root = parsed.getAsJsonObject();
                if (root.has(key) && root.get(key).isJsonObject()) {
                    JsonObject worldObj = root.getAsJsonObject(key);
                    if (worldObj.has("newEntries") && worldObj.get("newEntries").isJsonArray()) {
                        for (JsonElement elem : worldObj.getAsJsonArray("newEntries")) {
                            if (elem.isJsonPrimitive()) {
                                ACKNOWLEDGED_NEW_ENTRIES.add(elem.getAsString().toLowerCase(Locale.ROOT));
                            }
                        }
                    }
                    if (worldObj.has("badges") && worldObj.get("badges").isJsonObject()) {
                        JsonObject badgesObj = worldObj.getAsJsonObject("badges");
                        for (Map.Entry<String, JsonElement> e : badgesObj.entrySet()) {
                            if (e.getValue().isJsonPrimitive()) {
                                ACKNOWLEDGED_BADGES.put(e.getKey().toLowerCase(Locale.ROOT), e.getValue().getAsInt());
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
    }

    private static void saveAcknowledgedEntries() {
        String key = getCurrentWorldKey();
        loadedEntriesWorldKey = key;
        File file = SEEN_ENTRIES_FILE.toFile();
        JsonObject root = new JsonObject();

        if (file.exists()) {
            try (FileReader reader = new FileReader(file, StandardCharsets.UTF_8)) {
                JsonElement parsed = JsonParser.parseReader(reader);
                if (parsed != null && parsed.isJsonObject()) {
                    root = parsed.getAsJsonObject();
                }
            } catch (Exception ignored) {}
        }

        JsonObject worldObj = new JsonObject();
        JsonArray newArr = new JsonArray();
        for (String id : ACKNOWLEDGED_NEW_ENTRIES) {
            newArr.add(id);
        }
        worldObj.add("newEntries", newArr);

        JsonObject badgesObj = new JsonObject();
        for (Map.Entry<String, Integer> e : ACKNOWLEDGED_BADGES.entrySet()) {
            badgesObj.addProperty(e.getKey(), e.getValue());
        }
        worldObj.add("badges", badgesObj);

        root.add(key, worldObj);

        try {
            if (file.getParentFile() != null && !file.getParentFile().exists()) {
                file.getParentFile().mkdirs();
            }
            try (FileWriter writer = new FileWriter(file, StandardCharsets.UTF_8)) {
                GSON.toJson(root, writer);
            }
        } catch (Exception ignored) {}
    }

    public static void acknowledgeEntry(OrganizerEntry entry) {
        if (entry == null) return;
        String key = entry.getId().toLowerCase(Locale.ROOT);
        if ("minecraft:recipe_book".equals(key)) {
            acknowledgeRecipeBook();
            return;
        }
        ensureEntriesLoaded();
        ACKNOWLEDGED_BADGES.put(key, entry.getBadgeCount());
        if (entry.hasRawNew()) {
            ACKNOWLEDGED_NEW_ENTRIES.add(key);
        }
        saveAcknowledgedEntries();
    }

    public static boolean hasUnacknowledgedNotification(OrganizerEntry entry) {
        if (entry == null) return false;
        String key = entry.getId().toLowerCase(Locale.ROOT);
        if ("minecraft:recipe_book".equals(key)) {
            return getUnseenCraftingRecipesCount() > 0;
        }

        ensureEntriesLoaded();
        boolean changed = false;

        boolean rawNew = entry.hasRawNew();
        Boolean prevNew = LAST_RAW_HAS_NEW.put(key, rawNew);
        if (!rawNew || (prevNew != null && !prevNew)) {
            if (ACKNOWLEDGED_NEW_ENTRIES.remove(key)) {
                changed = true;
            }
        }
        boolean activeNew = rawNew && !ACKNOWLEDGED_NEW_ENTRIES.contains(key);

        int curBadge = entry.getBadgeCount();
        Integer ackBadge = ACKNOWLEDGED_BADGES.get(key);
        if (ackBadge != null && curBadge < ackBadge) {
            ACKNOWLEDGED_BADGES.put(key, curBadge);
            ackBadge = curBadge;
            changed = true;
        }
        boolean activeBadge = (ackBadge == null) ? (curBadge > 0) : (curBadge > ackBadge);

        if (changed) {
            saveAcknowledgedEntries();
        }
        return activeNew || activeBadge;
    }

    public static void renderXpShimmerOutline(GuiGraphics guiGraphics, int x, int y, int width, int height, int rgb1) {
        renderXpShimmerOutline(guiGraphics, x, y, width, height, rgb1, OrganizerConfig.getGlowColor2Rgb());
    }

    public static void renderXpShimmerOutline(GuiGraphics guiGraphics, int x, int y, int width, int height, int rgb1, int rgb2) {
        long time = Util.getMillis();
        boolean rounded = OrganizerConfig.isGlowRoundedCorners();

        int r1 = (rgb1 >>> 16) & 0xFF;
        int g1 = (rgb1 >>> 8) & 0xFF;
        int b1 = rgb1 & 0xFF;

        int r2 = (rgb2 >>> 16) & 0xFF;
        int g2 = (rgb2 >>> 8) & 0xFF;
        int b2 = rgb2 & 0xFF;

        float globalPulse = (float) (Math.sin(time / 220.0) * 0.5 + 0.5);
        int haloAlpha = 60 + Math.round(globalPulse * 65.0f);
        int hr = Math.round(r1 + (r2 - r1) * globalPulse * 0.5f);
        int hg = Math.round(g1 + (g2 - g1) * globalPulse * 0.5f);
        int hb = Math.round(b1 + (b2 - b1) * globalPulse * 0.5f);
        int haloColor = (haloAlpha << 24) | (hr << 16) | (hg << 8) | hb;

        // Закрываем по 3 внешних пикселя у каждого скошенного угла кнопки
        int cTL = evalWaveColor(time, 0, r1, g1, b1, r2, g2, b2);
        guiGraphics.fill(x, y, x + 2, y + 1, cTL);
        guiGraphics.fill(x, y + 1, x + 1, y + 2, cTL);

        int cTR = evalWaveColor(time, width - 1, r1, g1, b1, r2, g2, b2);
        guiGraphics.fill(x + width - 2, y, x + width, y + 1, cTR);
        guiGraphics.fill(x + width - 1, y + 1, x + width, y + 2, cTR);

        int cBL = evalWaveColor(time, height + 12, r1, g1, b1, r2, g2, b2);
        guiGraphics.fill(x, y + height - 1, x + 2, y + height, cBL);
        guiGraphics.fill(x, y + height - 2, x + 1, y + height - 1, cBL);

        int cBR = evalWaveColor(time, width - 1 + height + 12, r1, g1, b1, r2, g2, b2);
        guiGraphics.fill(x + width - 2, y + height - 1, x + width, y + height, cBR);
        guiGraphics.fill(x + width - 1, y + height - 2, x + width, y + height - 1, cBR);

        int step = 2;
        if (rounded) {
            guiGraphics.fill(x, y - 2, x + width, y - 1, haloColor);
            guiGraphics.fill(x, y + height + 1, x + width, y + height + 2, haloColor);
            guiGraphics.fill(x - 2, y, x - 1, y + height, haloColor);
            guiGraphics.fill(x + width + 1, y, x + width + 2, y + height, haloColor);
            guiGraphics.fill(x - 1, y - 1, x, y, haloColor);
            guiGraphics.fill(x + width, y - 1, x + width + 1, y, haloColor);
            guiGraphics.fill(x - 1, y + height, x, y + height + 1, haloColor);
            guiGraphics.fill(x + width, y + height, x + width + 1, y + height + 1, haloColor);

            for (int dx = 0; dx < width; dx += step) {
                int segW = Math.min(step, width - dx);
                guiGraphics.fill(x + dx, y - 1, x + dx + segW, y, evalWaveColor(time, dx, r1, g1, b1, r2, g2, b2));
                guiGraphics.fill(x + dx, y + height, x + dx + segW, y + height + 1, evalWaveColor(time, dx + height + 12, r1, g1, b1, r2, g2, b2));
            }
            for (int dy = 0; dy < height; dy += step) {
                int segH = Math.min(step, height - dy);
                guiGraphics.fill(x - 1, y + dy, x, y + dy + segH, evalWaveColor(time, dy, r1, g1, b1, r2, g2, b2));
                guiGraphics.fill(x + width, y + dy, x + width + 1, y + dy + segH, evalWaveColor(time, dy + width + 12, r1, g1, b1, r2, g2, b2));
            }
        } else {
            guiGraphics.fill(x - 2, y - 2, x + width + 2, y - 1, haloColor);
            guiGraphics.fill(x - 2, y + height + 1, x + width + 2, y + height + 2, haloColor);
            guiGraphics.fill(x - 2, y - 1, x - 1, y + height + 1, haloColor);
            guiGraphics.fill(x + width + 1, y - 1, x + width + 2, y + height + 1, haloColor);

            for (int dx = -1; dx < width + 1; dx += step) {
                int segW = Math.min(step, (width + 1) - dx);
                guiGraphics.fill(x + dx, y - 1, x + dx + segW, y, evalWaveColor(time, dx, r1, g1, b1, r2, g2, b2));
                guiGraphics.fill(x + dx, y + height, x + dx + segW, y + height + 1, evalWaveColor(time, dx + height + 12, r1, g1, b1, r2, g2, b2));
            }
            for (int dy = 0; dy < height; dy += step) {
                int segH = Math.min(step, height - dy);
                guiGraphics.fill(x - 1, y + dy, x, y + dy + segH, evalWaveColor(time, dy, r1, g1, b1, r2, g2, b2));
                guiGraphics.fill(x + width, y + dy, x + width + 1, y + dy + segH, evalWaveColor(time, dy + width + 12, r1, g1, b1, r2, g2, b2));
            }
        }
    }

    private static int evalWaveColor(long time, int pos, int r1, int g1, int b1, int r2, int g2, int b2) {
        double phase = (time / 150.0) - (pos * 0.35);
        float wave = (float) (Math.sin(phase) * 0.5 + 0.5);
        int r = Math.clamp(Math.round(r1 + (r2 - r1) * wave), 0, 255);
        int g = Math.clamp(Math.round(g1 + (g2 - g1) * wave), 0, 255);
        int b = Math.clamp(Math.round(b1 + (b2 - b1) * wave), 0, 255);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    public static void openOrganizerScreen() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        float yRot = mc.player.getYRot();
        organizerOpenState = true;
        mc.player.getRecipeBook().setOpen(RecipeBookType.CRAFTING, false);
        mc.setScreen(new OrganizerScreen(mc.player));
        mc.player.setYRot(yRot);
        mc.player.yBodyRot = yRot;
        mc.player.yHeadRot = yRot;
    }

    public static void openVanillaRecipeBook() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        float yRot = mc.player.getYRot();
        organizerOpenState = false;
        mc.player.getRecipeBook().setOpen(RecipeBookType.CRAFTING, true);
        mc.setScreen(new InventoryScreen(mc.player));
        mc.player.setYRot(yRot);
        mc.player.yBodyRot = yRot;
        mc.player.yHeadRot = yRot;
    }

    public static void closeToInventory() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        float yRot = mc.player.getYRot();
        organizerOpenState = false;
        mc.player.getRecipeBook().setOpen(RecipeBookType.CRAFTING, false);
        mc.setScreen(new InventoryScreen(mc.player));
        mc.player.setYRot(yRot);
        mc.player.yBodyRot = yRot;
        mc.player.yHeadRot = yRot;
    }

    public static class OrganizerInventoryButton extends Button {
        private final AbstractContainerScreen<?> parentScreen;
        private final boolean insideOrganizer;

        public OrganizerInventoryButton(AbstractContainerScreen<?> parentScreen, boolean insideOrganizer) {
            super(0, 0, 20, 18, Component.translatable("organizer580.button.tooltip"),
                    b -> {
                        if (insideOrganizer) {
                            closeToInventory();
                        } else {
                            openOrganizerScreen();
                        }
                    },
                    DEFAULT_NARRATION);
            this.parentScreen = parentScreen;
            this.insideOrganizer = insideOrganizer;
            this.setTooltip(Tooltip.create(Component.translatable("organizer580.button.tooltip")));
            updatePosition();
        }

        private void updatePosition() {
            boolean useCustom = !OrganizerConfig.isRecipeBookInOrganizer() || OrganizerConfig.isCustomButtonPos();
            int offX = useCustom ? OrganizerConfig.getButtonOffsetX() : 104;
            int offY = useCustom ? OrganizerConfig.getButtonOffsetY() : 61;
            this.setX(this.parentScreen.getGuiLeft() + offX);
            this.setY(this.parentScreen.getGuiTop() + offY);
        }

        @Override
        public void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
            updatePosition();
            ResourceLocation tex = this.isHovered() ? BUTTON_TEXTURE_HIGHLIGHTED : BUTTON_TEXTURE;
            guiGraphics.blit(tex, this.getX(), this.getY(), 0, 0, this.width, this.height, this.width, this.height);
            if (OrganizerAPI.hasAnyActiveGlow()) {
                renderXpShimmerOutline(guiGraphics, this.getX(), this.getY(), this.width, this.height,
                        OrganizerConfig.getGlowColorRgb(), OrganizerConfig.getGlowColor2Rgb());
            }
        }
    }

    @SubscribeEvent
    public static void onScreenOpening(ScreenEvent.Opening event) {
        if (event.getNewScreen() instanceof InventoryScreen && !(event.getNewScreen() instanceof OrganizerScreen)) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && organizerOpenState && !mc.player.getRecipeBook().isOpen(RecipeBookType.CRAFTING)) {
                event.setNewScreen(new OrganizerScreen(mc.player));
            }
        }
    }

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof InventoryScreen screen) {
            if (OrganizerConfig.isRecipeBookInOrganizer()) {
                int targetX = screen.getGuiLeft() + 104;
                int targetY = screen.getGuiTop() + 61;
                for (GuiEventListener listener : screen.children()) {
                    if (listener instanceof ImageButton imgBtn
                            && imgBtn.getWidth() == 20
                            && imgBtn.getHeight() == 18
                            && Math.abs(imgBtn.getX() - targetX) <= 2
                            && Math.abs(imgBtn.getY() - targetY) <= 2) {
                        imgBtn.visible = false;
                        imgBtn.active = false;
                    }
                }
            }

            for (GuiEventListener listener : screen.children()) {
                if (listener instanceof OrganizerInventoryButton) return;
            }

            event.addListener(new OrganizerInventoryButton(screen, false));
        }
    }

    @SubscribeEvent
    public static void onMouseReleased(ScreenEvent.MouseButtonReleased.Post event) {
        if (event.getScreen() instanceof InventoryScreen screen) {
            if (screen.getFocused() instanceof ImageButton imgBtn
                    && imgBtn.getWidth() == 20
                    && imgBtn.getHeight() == 18) {
                imgBtn.setFocused(false);
                screen.setFocused(null);
            }
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        organizerOpenState = false;
        cachedUnseenRecipes = 0;
        lastRecipeCheckMs = 0L;
        loadedWorldKey = null;
        loadedEntriesWorldKey = null;
        ACKNOWLEDGED_RECIPES.clear();
        ACKNOWLEDGED_BADGES.clear();
        ACKNOWLEDGED_NEW_ENTRIES.clear();
        LAST_RAW_HAS_NEW.clear();
    }
}