package dev.gkissel.forgeweave.fabric.client;

import java.util.List;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import dev.gkissel.forgeweave.fabric.config.ModConfig;
import dev.gkissel.forgeweave.fabric.config.ModConfigSpec;
import dev.gkissel.forgeweave.fabric.loader.ModContainer;

/**
 * The config screen: one button per file, and a page of options behind each. The labels are the ones
 * NeoForge's screen reads. Mod Menu opens it, and without Mod Menu the files are edited by hand.
 */
public final class ConfigurationScreen extends OptionsSubScreen {
    private static final int WIDGET_WIDTH = 150;
    private static final int WIDGET_HEIGHT = 20;
    private static final int GOOD = 0xFFE0E0E0;
    private static final int BAD = 0xFFFF5555;

    private final String modId;

    public ConfigurationScreen(ModContainer container, Screen parent) {
        super(parent, Minecraft.getInstance().options, Component.literal(FabricLoader.getInstance()
                .getModContainer(container.getModId()).orElseThrow().getMetadata().getName()));
        modId = container.getModId();
    }

    @Override
    protected void addOptions() {
        list.addSmall(ModConfig.of(modId).stream().map(this::file).toList());
    }

    private AbstractWidget file(ModConfig config) {
        Button button = Button.builder(Component.translatable(section(config)),
                pressed -> minecraft.setScreen(new Page(this, config))).width(WIDGET_WIDTH).build();
        // A world's options are there while it runs, and on someone else's server they are the server's.
        button.active = config.isEditable();
        return button;
    }

    private String section(ModConfig config) {
        return modId + ".configuration.section." + config.getFileName().replaceAll("[^a-zA-Z0-9]+", ".");
    }

    /** The options of one file. */
    private static final class Page extends OptionsSubScreen {
        private final ModConfig config;
        private boolean changed;

        Page(ConfigurationScreen parent, ModConfig config) {
            super(parent, parent.options, Component.translatable(parent.section(config) + ".title"));
            this.config = config;
        }

        @Override
        protected void addOptions() {
            List<String> section = List.of();
            for (ModConfigSpec.ConfigValue<?> value : config.getSpec().values()) {
                List<String> path = value.getPath();
                List<String> parent = path.subList(0, path.size() - 1);
                if (!parent.equals(section)) {
                    section = parent;
                    if (!parent.isEmpty()) {
                        list.addSmall(new StringWidget(WIDGET_WIDTH, WIDGET_HEIGHT,
                                label(parent.getLast()).copy().withStyle(ChatFormatting.YELLOW), font), null);
                    }
                }
                Component name = label(path.getLast());
                StringWidget label = new StringWidget(WIDGET_WIDTH, WIDGET_HEIGHT, name, font);
                AbstractWidget editor = editor(value, name);
                Tooltip tooltip = Tooltip.create(Component.empty().append(name).append("\n")
                        .append(value.getComment().replaceAll("(?m)^ ", "")));
                label.setTooltip(tooltip);
                editor.setTooltip(tooltip);
                list.addSmall(label, editor);
            }
        }

        private Component label(String name) {
            return Component.translatable(config.getModId() + ".configuration." + name);
        }

        private <T> AbstractWidget editor(ModConfigSpec.ConfigValue<T> value, Component name) {
            List<T> choices = value.choices();
            if (!choices.isEmpty()) {
                return CycleButton.<T>builder(Page::show).withValues(choices).withInitialValue(value.getRaw()).displayOnlyValue()
                        .create(0, 0, WIDGET_WIDTH, WIDGET_HEIGHT, name, (button, chosen) -> {
                            value.set(chosen);
                            changed = true;
                        });
            }
            EditBox box = new EditBox(font, WIDGET_WIDTH, WIDGET_HEIGHT, name);
            box.setMaxLength(Short.MAX_VALUE);
            box.setValue(value.asText());
            box.setResponder(typed -> {
                boolean good = value.setText(typed);
                changed |= good;
                box.setTextColor(good ? GOOD : BAD);
            });
            return box;
        }

        private static Component show(Object value) {
            return value instanceof Boolean on ? on ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF
                    : Component.literal(value.toString());
        }

        @Override
        public void removed() {
            super.removed();
            if (changed) {
                changed = false;
                config.saveChanges();
            }
        }
    }
}
