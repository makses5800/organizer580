package ru.makses580.organizer580;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

public class OrganizerEntry {
    private final String id;
    private final Component title;
    private final Supplier<ItemStack> iconItemSupplier;
    private final ResourceLocation iconTexture;
    private final ResourceLocation buttonNormal;
    private final ResourceLocation buttonHighlighted;
    private final boolean buttonUseSprite;
    private final Runnable onClick;
    private final BooleanSupplier visible;
    private final BooleanSupplier hasNew;
    private final IntSupplier badgeCount;
    private final Supplier<List<Component>> extraTooltip;
    private final int order;

    private OrganizerEntry(Builder builder) {
        this.id = Objects.requireNonNull(builder.id, "id");
        this.title = Objects.requireNonNull(builder.title, "title");
        this.iconItemSupplier = builder.iconItemSupplier;
        this.iconTexture = builder.iconTexture;
        this.buttonNormal = builder.buttonNormal;
        this.buttonHighlighted = builder.buttonHighlighted;
        this.buttonUseSprite = builder.buttonUseSprite;
        this.onClick = Objects.requireNonNull(builder.onClick, "onClick");
        this.visible = builder.visible != null ? builder.visible : () -> true;
        this.hasNew = builder.hasNew != null ? builder.hasNew : () -> false;
        this.badgeCount = builder.badgeCount != null ? builder.badgeCount : () -> 0;
        this.extraTooltip = builder.extraTooltip != null ? builder.extraTooltip : Collections::emptyList;
        this.order = builder.order;
    }

    public String getId() {
        return id;
    }

    public Component getTitle() {
        return title;
    }

    public boolean hasButtonIcon() {
        return buttonNormal != null;
    }

    public ResourceLocation getButtonNormal() {
        return buttonNormal;
    }

    public ResourceLocation getButtonHighlighted() {
        return buttonHighlighted != null ? buttonHighlighted : buttonNormal;
    }

    public boolean isButtonUseSprite() {
        return buttonUseSprite;
    }

    public ItemStack getIconItem() {
        if (iconItemSupplier != null) {
            ItemStack stack = iconItemSupplier.get();
            if (stack != null && !stack.isEmpty()) {
                return stack;
            }
        }
        return new ItemStack(Items.BOOK);
    }

    public ResourceLocation getIconTexture() {
        return iconTexture;
    }

    public boolean isVisible() {
        try {
            return visible.getAsBoolean();
        } catch (Exception ignored) {
            return true;
        }
    }

    public int getBadgeCount() {
        try {
            return Math.max(0, badgeCount.getAsInt());
        } catch (Exception ignored) {
            return 0;
        }
    }

    public boolean hasRawNew() {
        try {
            return hasNew.getAsBoolean();
        } catch (Exception ignored) {
            return false;
        }
    }

    public boolean hasNotification() {
        return hasRawNew() || getBadgeCount() > 0;
    }

    public List<Component> getExtraTooltip() {
        try {
            List<Component> list = extraTooltip.get();
            return list != null ? list : Collections.emptyList();
        } catch (Exception ignored) {
            return Collections.emptyList();
        }
    }

    public int getOrder() {
        return order;
    }

    public void executeClick() {
        onClick.run();
    }

    public static Builder builder(String id, Component title) {
        return new Builder(id, title);
    }

    public static class Builder {
        private final String id;
        private final Component title;
        private Supplier<ItemStack> iconItemSupplier;
        private ResourceLocation iconTexture;
        private ResourceLocation buttonNormal;
        private ResourceLocation buttonHighlighted;
        private boolean buttonUseSprite = false;
        private Runnable onClick = () -> {};
        private BooleanSupplier visible = () -> true;
        private BooleanSupplier hasNew = () -> false;
        private IntSupplier badgeCount = () -> 0;
        private Supplier<List<Component>> extraTooltip = Collections::emptyList;
        private int order = 0;

        public Builder(String id, Component title) {
            this.id = id;
            this.title = title;
        }

        public Builder buttonTextures(ResourceLocation normal, ResourceLocation highlighted) {
            this.buttonNormal = normal;
            this.buttonHighlighted = highlighted;
            this.buttonUseSprite = false;
            return this;
        }

        public Builder buttonSprites(ResourceLocation normalSprite, ResourceLocation highlightedSprite) {
            this.buttonNormal = normalSprite;
            this.buttonHighlighted = highlightedSprite;
            this.buttonUseSprite = true;
            return this;
        }

        public Builder iconItem(ItemStack stack) {
            ItemStack copy = stack != null ? stack.copy() : ItemStack.EMPTY;
            this.iconItemSupplier = () -> copy;
            this.iconTexture = null;
            return this;
        }

        public Builder iconItem(Supplier<ItemStack> supplier) {
            this.iconItemSupplier = supplier;
            this.iconTexture = null;
            return this;
        }

        public Builder iconTexture(ResourceLocation texture) {
            this.iconTexture = texture;
            this.iconItemSupplier = null;
            return this;
        }

        public Builder onClick(Runnable onClick) {
            this.onClick = onClick != null ? onClick : () -> {};
            return this;
        }

        public Builder visible(BooleanSupplier visible) {
            this.visible = visible != null ? visible : () -> true;
            return this;
        }

        public Builder hasNew(BooleanSupplier hasNew) {
            this.hasNew = hasNew != null ? hasNew : () -> false;
            return this;
        }

        public Builder badgeCount(IntSupplier badgeCount) {
            this.badgeCount = badgeCount != null ? badgeCount : () -> 0;
            return this;
        }

        public Builder extraTooltip(Supplier<List<Component>> extraTooltip) {
            this.extraTooltip = extraTooltip != null ? extraTooltip : Collections::emptyList;
            return this;
        }

        public Builder order(int order) {
            this.order = order;
            return this;
        }

        public OrganizerEntry build() {
            return new OrganizerEntry(this);
        }
    }
}