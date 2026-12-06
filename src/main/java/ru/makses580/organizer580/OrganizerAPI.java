package ru.makses580.organizer580;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLEnvironment;

import java.util.*;
import java.util.function.Predicate;

public class OrganizerAPI {

    private static final Map<String, OrganizerEntry> ENTRIES = new LinkedHashMap<>();
    private static Runnable openOrganizerHandler = () -> {};
    private static Predicate<OrganizerEntry> notificationChecker = OrganizerEntry::hasNotification;

    public static synchronized void register(OrganizerEntry entry) {
        if (entry == null || entry.getId().isEmpty()) return;
        ENTRIES.put(entry.getId().toLowerCase(Locale.ROOT), entry);
    }

    public static void register(String id, Component title, ResourceLocation buttonNormal, ResourceLocation buttonHighlighted, Runnable onClick) {
        register(OrganizerEntry.builder(id, title)
                .buttonTextures(buttonNormal, buttonHighlighted)
                .onClick(onClick)
                .build());
    }

    public static void register(String id, Component title, ItemStack icon, Runnable onClick) {
        register(OrganizerEntry.builder(id, title)
                .iconItem(icon)
                .onClick(onClick)
                .build());
    }

    public static synchronized List<OrganizerEntry> getAllEntries() {
        List<OrganizerEntry> result = new ArrayList<>();
        for (OrganizerEntry entry : ENTRIES.values()) {
            if (entry.isVisible()) {
                result.add(entry);
            }
        }
        result.sort(Comparator.comparingInt(OrganizerEntry::getOrder));
        return result;
    }

    public static synchronized List<OrganizerEntry> getVisibleEntries() {
        List<OrganizerEntry> result = new ArrayList<>();
        for (OrganizerEntry entry : ENTRIES.values()) {
            if (entry.isVisible() && OrganizerConfig.isEntryEnabled(entry.getId())) {
                result.add(entry);
            }
        }
        result.sort(Comparator.comparingInt(OrganizerEntry::getOrder));
        return result;
    }

    public static boolean isEntryEnabledInOrganizer(String id) {
        return OrganizerConfig.isEntryEnabled(id);
    }

    static void setNotificationChecker(Predicate<OrganizerEntry> checker) {
        notificationChecker = checker != null ? checker : OrganizerEntry::hasNotification;
    }

    public static boolean hasEntryActiveGlow(OrganizerEntry entry) {
        return entry != null
                && entry.isVisible()
                && OrganizerConfig.isEntryEnabled(entry.getId())
                && OrganizerConfig.isEntryGlowEnabled(entry.getId())
                && notificationChecker.test(entry);
    }

    public static boolean hasAnyActiveGlow() {
        if (!OrganizerConfig.isOrganizerGlowEnabled()) return false;
        for (OrganizerEntry entry : getVisibleEntries()) {
            if (hasEntryActiveGlow(entry)) {
                return true;
            }
        }
        return false;
    }

    public static int getTotalBadgeCount() {
        int total = 0;
        for (OrganizerEntry entry : getVisibleEntries()) {
            total += entry.getBadgeCount();
        }
        return total;
    }

    static void setOpenOrganizerHandler(Runnable handler) {
        openOrganizerHandler = handler != null ? handler : () -> {};
    }

    public static void openOrganizer() {
        if (FMLEnvironment.dist.isClient()) {
            openOrganizerHandler.run();
        }
    }
}