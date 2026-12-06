package ru.makses580.organizer580;

import net.neoforged.neoforge.common.ModConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class OrganizerConfig {

    public enum ViewMode {
        LIST,
        GRID
    }

    public record ColorPreset(String hex1, String hex2, String translationKey) {}

    public static final List<ColorPreset> GLOW_PRESETS = List.of(
            new ColorPreset("80FF20", "EEFF88", "organizer580.color.xp_green"),
            new ColorPreset("111111", "AA00FF", "organizer580.color.enderman"),
            new ColorPreset("111111", "338773", "organizer580.color.sculk"),
            new ColorPreset("141414", "FF4422", "organizer580.color.nether"),
            new ColorPreset("101828", "44AAFF", "organizer580.color.abyss"),
            new ColorPreset("1A0B1C", "FF55AA", "organizer580.color.amethyst"),
            new ColorPreset("0D0D0D", "666666", "organizer580.color.shadow"),
            new ColorPreset("FFAA00", "FFFF88", "organizer580.color.gold"),
            new ColorPreset("00BBFF", "AAFFFF", "organizer580.color.aqua"),
            new ColorPreset("FF3333", "FFAAAA", "organizer580.color.red"),
            new ColorPreset("AA33FF", "EEAAFF", "organizer580.color.purple"),
            new ColorPreset("00CC66", "88FFBB", "organizer580.color.emerald"),
            new ColorPreset("AAAAAA", "FFFFFF", "organizer580.color.white")
    );

    public static final ModConfigSpec CLIENT_SPEC;
    public static final Client CLIENT;

    static {
        Pair<Client, ModConfigSpec> pair = new ModConfigSpec.Builder().configure(Client::new);
        CLIENT_SPEC = pair.getRight();
        CLIENT = pair.getLeft();
    }

    public static class Client {
        public final ModConfigSpec.BooleanValue recipeBookInOrganizer;
        public final ModConfigSpec.BooleanValue customButtonPos;
        public final ModConfigSpec.IntValue buttonOffsetX;
        public final ModConfigSpec.IntValue buttonOffsetY;
        public final ModConfigSpec.EnumValue<ViewMode> viewMode;

        public final ModConfigSpec.BooleanValue organizerGlowEnabled;
        public final ModConfigSpec.BooleanValue glowRoundedCorners;
        public final ModConfigSpec.ConfigValue<String> glowColorHex;
        public final ModConfigSpec.ConfigValue<String> glowColor2Hex;
        public final ModConfigSpec.BooleanValue liftNotifications;
        public final ModConfigSpec.BooleanValue detailedTooltips;

        public final ModConfigSpec.ConfigValue<List<? extends String>> disabledEntries;
        public final ModConfigSpec.ConfigValue<List<? extends String>> glowDisabledEntries;
        public final ModConfigSpec.ConfigValue<List<? extends String>> pinnedEntries;

        public Client(ModConfigSpec.Builder builder) {
            builder.push("general");

            recipeBookInOrganizer = builder
                    .comment("Если true: кнопка Органайзера заменяет Книгу рецептов в инвентаре, а Книга рецептов открывается из Органайзера.")
                    .define("recipeBookInOrganizer", true);

            customButtonPos = builder
                    .comment("Если true: использовать свои координаты X/Y для кнопки Органайзера даже когда Книга рецептов внутри него")
                    .define("customButtonPos", false);

            buttonOffsetX = builder
                    .comment("Смещение кнопки Органайзера по X относительно левого края инвентаря (когда recipeBookInOrganizer = false)")
                    .defineInRange("buttonOffsetX", 126, -500, 500);

            buttonOffsetY = builder
                    .comment("Смещение кнопки Органайзера по Y относительно верхнего края инвентаря (когда recipeBookInOrganizer = false)")
                    .defineInRange("buttonOffsetY", 61, -500, 500);

            viewMode = builder
                    .comment("Режим отображения пунктов (LIST или GRID)")
                    .defineEnum("viewMode", ViewMode.LIST);

            organizerGlowEnabled = builder
                    .comment("Показывать ли переливающуюся обводку на кнопке Органайзера в инвентаре, если есть новинки")
                    .define("organizerGlowEnabled", true);

            glowRoundedCorners = builder
                    .comment("Сглаженные (true) или полные прямоугольные (false) уголки обводки")
                    .define("glowRoundedCorners", true);

            glowColorHex = builder
                    .comment("Основной HEX-цвет переливающейся обводки")
                    .define("glowColorHex", "80FF20");

            glowColor2Hex = builder
                    .comment("Второй HEX-цвет (блик) переливающейся обводки")
                    .define("glowColor2Hex", "EEFF88");

            liftNotifications = builder
                    .comment("Поднимать ли пункты с новыми уведомлениями наверх списка")
                    .define("liftNotifications", true);

            detailedTooltips = builder
                    .comment("Показывать ли дополнительные строки подсказок от модов при наведении")
                    .define("detailedTooltips", true);

            disabledEntries = builder
                    .comment("Список ID пунктов, отключённых в Органайзере")
                    .defineListAllowEmpty("disabledEntries", ArrayList::new, () -> "", o -> o instanceof String);

            glowDisabledEntries = builder
                    .comment("Список ID пунктов, для которых отключена переливающаяся обводка")
                    .defineListAllowEmpty("glowDisabledEntries", ArrayList::new, () -> "", o -> o instanceof String);

            pinnedEntries = builder
                    .comment("Список ID закреплённых пунктов (всегда сверху)")
                    .defineListAllowEmpty("pinnedEntries", ArrayList::new, () -> "", o -> o instanceof String);

            builder.pop();
        }
    }

    public static boolean isRecipeBookInOrganizer() {
        try {
            if (CLIENT_SPEC.isLoaded()) return CLIENT.recipeBookInOrganizer.get();
        } catch (Exception ignored) {}
        return true;
    }

    public static void setRecipeBookInOrganizer(boolean value) {
        try {
            if (CLIENT_SPEC.isLoaded()) {
                CLIENT.recipeBookInOrganizer.set(value);
                CLIENT.recipeBookInOrganizer.save();
            }
        } catch (Exception ignored) {}
    }

    public static boolean isCustomButtonPos() {
        try {
            if (CLIENT_SPEC.isLoaded()) return CLIENT.customButtonPos.get();
        } catch (Exception ignored) {}
        return false;
    }

    public static void setCustomButtonPos(boolean value) {
        try {
            if (CLIENT_SPEC.isLoaded()) {
                CLIENT.customButtonPos.set(value);
                CLIENT.customButtonPos.save();
            }
        } catch (Exception ignored) {}
    }

    public static int getButtonOffsetX() {
        try {
            if (CLIENT_SPEC.isLoaded()) return CLIENT.buttonOffsetX.get();
        } catch (Exception ignored) {}
        return 126;
    }

    public static void setButtonOffsetX(int x) {
        try {
            if (CLIENT_SPEC.isLoaded()) {
                CLIENT.buttonOffsetX.set(Math.clamp(x, -500, 500));
                CLIENT.buttonOffsetX.save();
            }
        } catch (Exception ignored) {}
    }

    public static int getButtonOffsetY() {
        try {
            if (CLIENT_SPEC.isLoaded()) return CLIENT.buttonOffsetY.get();
        } catch (Exception ignored) {}
        return 61;
    }

    public static void setButtonOffsetY(int y) {
        try {
            if (CLIENT_SPEC.isLoaded()) {
                CLIENT.buttonOffsetY.set(Math.clamp(y, -500, 500));
                CLIENT.buttonOffsetY.save();
            }
        } catch (Exception ignored) {}
    }

    public static ViewMode getViewMode() {
        try {
            if (CLIENT_SPEC.isLoaded()) return CLIENT.viewMode.get();
        } catch (Exception ignored) {}
        return ViewMode.LIST;
    }

    public static void setViewMode(ViewMode mode) {
        try {
            if (CLIENT_SPEC.isLoaded()) {
                CLIENT.viewMode.set(mode);
                CLIENT.viewMode.save();
            }
        } catch (Exception ignored) {}
    }

    public static boolean isOrganizerGlowEnabled() {
        try {
            if (CLIENT_SPEC.isLoaded()) return CLIENT.organizerGlowEnabled.get();
        } catch (Exception ignored) {}
        return true;
    }

    public static void setOrganizerGlowEnabled(boolean value) {
        try {
            if (CLIENT_SPEC.isLoaded()) {
                CLIENT.organizerGlowEnabled.set(value);
                CLIENT.organizerGlowEnabled.save();
            }
        } catch (Exception ignored) {}
    }

    public static boolean isGlowRoundedCorners() {
        try {
            if (CLIENT_SPEC.isLoaded()) return CLIENT.glowRoundedCorners.get();
        } catch (Exception ignored) {}
        return true;
    }

    public static void setGlowRoundedCorners(boolean value) {
        try {
            if (CLIENT_SPEC.isLoaded()) {
                CLIENT.glowRoundedCorners.set(value);
                CLIENT.glowRoundedCorners.save();
            }
        } catch (Exception ignored) {}
    }

    public static String getGlowColorHex() {
        try {
            if (CLIENT_SPEC.isLoaded()) {
                String s = CLIENT.glowColorHex.get();
                if (s != null && !s.isEmpty()) return s.replace("#", "").trim().toUpperCase(Locale.ROOT);
            }
        } catch (Exception ignored) {}
        return "80FF20";
    }

    public static void setGlowColorHex(String hex) {
        try {
            if (CLIENT_SPEC.isLoaded() && hex != null) {
                CLIENT.glowColorHex.set(hex.replace("#", "").trim().toUpperCase(Locale.ROOT));
                CLIENT.glowColorHex.save();
            }
        } catch (Exception ignored) {}
    }

    public static String getGlowColor2Hex() {
        try {
            if (CLIENT_SPEC.isLoaded()) {
                String s = CLIENT.glowColor2Hex.get();
                if (s != null && !s.isEmpty()) return s.replace("#", "").trim().toUpperCase(Locale.ROOT);
            }
        } catch (Exception ignored) {}
        return "EEFF88";
    }

    public static void setGlowColor2Hex(String hex) {
        try {
            if (CLIENT_SPEC.isLoaded() && hex != null) {
                CLIENT.glowColor2Hex.set(hex.replace("#", "").trim().toUpperCase(Locale.ROOT));
                CLIENT.glowColor2Hex.save();
            }
        } catch (Exception ignored) {}
    }

    public static int getGlowColorRgb() {
        try {
            return Integer.parseInt(getGlowColorHex(), 16) & 0xFFFFFF;
        } catch (Exception ignored) {
            return 0x80FF20;
        }
    }

    public static int getGlowColor2Rgb() {
        try {
            return Integer.parseInt(getGlowColor2Hex(), 16) & 0xFFFFFF;
        } catch (Exception ignored) {
            return 0xEEFF88;
        }
    }

    public static String getGlowColorTranslationKey() {
        String hex1 = getGlowColorHex();
        String hex2 = getGlowColor2Hex();
        for (ColorPreset preset : GLOW_PRESETS) {
            if (preset.hex1().equalsIgnoreCase(hex1) && preset.hex2().equalsIgnoreCase(hex2)) {
                return preset.translationKey();
            }
        }
        return null;
    }

    public static void cycleGlowColor(boolean backwards) {
        String cur1 = getGlowColorHex();
        String cur2 = getGlowColor2Hex();
        int found = -1;
        for (int i = 0; i < GLOW_PRESETS.size(); i++) {
            ColorPreset p = GLOW_PRESETS.get(i);
            if (p.hex1().equalsIgnoreCase(cur1) && p.hex2().equalsIgnoreCase(cur2)) {
                found = i;
                break;
            }
        }
        int nextIdx;
        if (found == -1) {
            nextIdx = 0;
        } else {
            nextIdx = backwards
                    ? (found - 1 + GLOW_PRESETS.size()) % GLOW_PRESETS.size()
                    : (found + 1) % GLOW_PRESETS.size();
        }
        ColorPreset next = GLOW_PRESETS.get(nextIdx);
        setGlowColorHex(next.hex1());
        setGlowColor2Hex(next.hex2());
    }

    public static boolean isLiftNotifications() {
        try {
            if (CLIENT_SPEC.isLoaded()) return CLIENT.liftNotifications.get();
        } catch (Exception ignored) {}
        return true;
    }

    public static void setLiftNotifications(boolean value) {
        try {
            if (CLIENT_SPEC.isLoaded()) {
                CLIENT.liftNotifications.set(value);
                CLIENT.liftNotifications.save();
            }
        } catch (Exception ignored) {}
    }

    public static boolean isDetailedTooltips() {
        try {
            if (CLIENT_SPEC.isLoaded()) return CLIENT.detailedTooltips.get();
        } catch (Exception ignored) {}
        return true;
    }

    public static void setDetailedTooltips(boolean value) {
        try {
            if (CLIENT_SPEC.isLoaded()) {
                CLIENT.detailedTooltips.set(value);
                CLIENT.detailedTooltips.save();
            }
        } catch (Exception ignored) {}
    }

    public static boolean isEntryEnabled(String id) {
        if (id == null) return true;
        if ("minecraft:recipe_book".equalsIgnoreCase(id)) {
            return isRecipeBookInOrganizer();
        }
        return !containsInList(CLIENT.disabledEntries, id);
    }

    public static void setEntryEnabled(String id, boolean enabled) {
        if (id == null) return;
        if ("minecraft:recipe_book".equalsIgnoreCase(id)) {
            setRecipeBookInOrganizer(enabled);
            return;
        }
        setInList(CLIENT.disabledEntries, id, !enabled);
    }

    public static boolean isEntryGlowEnabled(String id) {
        if (id == null) return true;
        return !containsInList(CLIENT.glowDisabledEntries, id);
    }

    public static void setEntryGlowEnabled(String id, boolean enabled) {
        if (id == null) return;
        setInList(CLIENT.glowDisabledEntries, id, !enabled);
    }

    public static boolean isEntryPinned(String id) {
        if (id == null) return false;
        return containsInList(CLIENT.pinnedEntries, id);
    }

    public static void setEntryPinned(String id, boolean pinned) {
        if (id == null) return;
        setInList(CLIENT.pinnedEntries, id, pinned);
    }

    private static boolean containsInList(ModConfigSpec.ConfigValue<List<? extends String>> listVal, String id) {
        try {
            if (!CLIENT_SPEC.isLoaded()) return false;
            String key = id.toLowerCase(Locale.ROOT);
            for (String s : listVal.get()) {
                if (s != null && s.equalsIgnoreCase(key)) return true;
            }
        } catch (Exception ignored) {}
        return false;
    }

    private static void setInList(ModConfigSpec.ConfigValue<List<? extends String>> listVal, String id, boolean present) {
        try {
            if (!CLIENT_SPEC.isLoaded()) return;
            String key = id.toLowerCase(Locale.ROOT);
            List<String> copy = new ArrayList<>();
            for (String s : listVal.get()) {
                if (s != null && !s.equalsIgnoreCase(key)) {
                    copy.add(s);
                }
            }
            if (present) {
                copy.add(key);
            }
            listVal.set(copy);
            listVal.save();
        } catch (Exception ignored) {}
    }
}