package dev.gkissel.forgeweave.fabric.config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.annotation.Nullable;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.Config;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlFormat;

/**
 * The options of one config file: their paths, defaults, limits and comments, and the values read from
 * the file. {@link ModConfig} does the reading and writing. The files are the ones NeoForge writes, so
 * a pack can carry its config folder from one loader to the other.
 */
public final class ModConfigSpec {
    private final Map<List<String>, ConfigValue<?>> values;
    private final Map<List<String>, String> sectionComments;
    private final Config tree;
    @Nullable
    private CommentedConfig loaded;
    private Runnable save = () -> {};

    private ModConfigSpec(Map<List<String>, ConfigValue<?>> values, Map<List<String>, String> sectionComments) {
        this.values = values;
        this.sectionComments = sectionComments;
        tree = Config.of(LinkedHashMap::new, TomlFormat.instance());
        values.forEach((path, value) -> {
            tree.set(path, value);
            value.owner = this;
        });
    }

    /** Every option under its path, a section being another config. */
    public UnmodifiableConfig getSpec() {
        return tree;
    }

    /** The options in the order the file lists them. */
    public Collection<ConfigValue<?>> values() {
        return Collections.unmodifiableCollection(values.values());
    }

    public boolean isLoaded() {
        return loaded != null;
    }

    /** Writes the current values to the file. */
    public void save() {
        save.run();
    }

    void saveWith(Runnable save) {
        this.save = save;
    }

    /**
     * Takes the values of {@code file}, or of no file when it is {@code null}. An option it leaves out, or
     * holds a value for that the option does not allow, gets its default, and an unknown one is dropped.
     *
     * @return whether anything had to be corrected
     */
    boolean load(@Nullable UnmodifiableConfig file) {
        CommentedConfig next = CommentedConfig.of(LinkedHashMap::new, TomlFormat.instance());
        boolean corrected = file == null;
        for (Map.Entry<List<String>, ConfigValue<?>> entry : values.entrySet()) {
            List<String> path = entry.getKey();
            ConfigValue<?> value = entry.getValue();
            Object raw = file == null ? null : file.getRaw(path);
            Object accepted = value.accept(raw);
            corrected |= accepted == null;
            next.set(path, accepted == null ? value.write() : raw);
            next.setComment(path, value.comment);
        }
        sectionComments.forEach(next::setComment);
        loaded = next;
        values.values().forEach(value -> value.cached = null);
        return corrected || leaves(file) != values.size();
    }

    private static int leaves(@Nullable UnmodifiableConfig config) {
        int count = 0;
        if (config != null) {
            for (UnmodifiableConfig.Entry entry : config.entrySet()) {
                count += entry.getRawValue() instanceof UnmodifiableConfig section ? leaves(section) : 1;
            }
        }
        return count;
    }

    void unload() {
        loaded = null;
        values.values().forEach(value -> value.cached = null);
    }

    CommentedConfig contents() {
        return Objects.requireNonNull(loaded);
    }

    /** One option. */
    public abstract static class ConfigValue<T> implements Supplier<T> {
        private final List<String> path;
        private final Supplier<? extends T> defaultValue;
        private final String comment;
        private ModConfigSpec owner;
        @Nullable
        private volatile T cached;

        ConfigValue(List<String> path, Supplier<? extends T> defaultValue, String comment) {
            this.path = path;
            this.defaultValue = defaultValue;
            this.comment = comment;
        }

        /** What {@code raw}, read from a file, means, or {@code null} when the option does not allow it. */
        @Nullable
        abstract T accept(@Nullable Object raw);

        /** How a value is written to a file. */
        Object write(T value) {
            return value;
        }

        final Object write() {
            return write(getDefault());
        }

        public List<String> getPath() {
            return path;
        }

        /** What the file says about the option. */
        public String getComment() {
            return comment;
        }

        /** Every value the option can have, or none when they are too many to list. */
        public List<T> choices() {
            return List.of();
        }

        /** The value as the player types it. */
        public String asText() {
            return getRaw().toString();
        }

        /** Takes what the player typed, or leaves the value as it is when the option does not allow it. */
        public boolean setText(String text) {
            T value = accept(parse(text));
            if (value != null) {
                set(value);
            }
            return value != null;
        }

        @Nullable
        Object parse(String text) {
            try {
                return Double.valueOf(text.trim());
            } catch (NumberFormatException wrong) {
                return null;
            }
        }

        public T getDefault() {
            return defaultValue.get();
        }

        @Override
        public T get() {
            T value = cached;
            if (value == null) {
                value = getRaw();
                cached = value;
            }
            return value;
        }

        /** What the file says now. */
        public T getRaw() {
            if (owner == null || owner.loaded == null) {
                throw new IllegalStateException("Config value read before its file was loaded: " + String.join(".", path));
            }
            T value = accept(owner.loaded.getRaw(path));
            return value == null ? getDefault() : value;
        }

        /** Changes the value in memory. {@link ModConfigSpec#save()} writes it. */
        public void set(T value) {
            owner.contents().set(path, write(value));
            cached = null;
        }

        public void save() {
            owner.save();
        }
    }

    /** A yes or no. */
    public static final class BooleanValue extends ConfigValue<Boolean> implements BooleanSupplier {
        BooleanValue(List<String> path, Supplier<Boolean> defaultValue, String comment) {
            super(path, defaultValue, comment);
        }

        @Override
        Boolean accept(@Nullable Object raw) {
            if (raw instanceof String text && (text.equalsIgnoreCase("true") || text.equalsIgnoreCase("false"))) {
                return Boolean.valueOf(text);
            }
            return raw instanceof Boolean value ? value : null;
        }

        @Override
        public List<Boolean> choices() {
            return List.of(true, false);
        }

        @Override
        public boolean getAsBoolean() {
            return get();
        }
    }

    /** A whole number within limits. */
    public static final class IntValue extends ConfigValue<Integer> implements IntSupplier {
        private final int min;
        private final int max;

        IntValue(List<String> path, int defaultValue, int min, int max, String comment) {
            super(path, () -> defaultValue, comment);
            this.min = min;
            this.max = max;
        }

        @Override
        Integer accept(@Nullable Object raw) {
            return raw instanceof Number number && number.doubleValue() == number.intValue()
                    && number.intValue() >= min && number.intValue() <= max ? number.intValue() : null;
        }

        @Override
        public int getAsInt() {
            return get();
        }
    }

    /** A number within limits. */
    public static final class DoubleValue extends ConfigValue<Double> implements DoubleSupplier {
        private final double min;
        private final double max;

        DoubleValue(List<String> path, double defaultValue, double min, double max, String comment) {
            super(path, () -> defaultValue, comment);
            this.min = min;
            this.max = max;
        }

        @Override
        Double accept(@Nullable Object raw) {
            return raw instanceof Number number && number.doubleValue() >= min && number.doubleValue() <= max
                    ? number.doubleValue() : null;
        }

        @Override
        public double getAsDouble() {
            return get();
        }
    }

    /** One constant of an enum, written by name. */
    public static final class EnumValue<E extends Enum<E>> extends ConfigValue<E> {
        private final Class<E> type;

        EnumValue(List<String> path, E defaultValue, String comment) {
            super(path, () -> defaultValue, comment);
            type = defaultValue.getDeclaringClass();
        }

        @Override
        E accept(@Nullable Object raw) {
            if (type.isInstance(raw)) {
                return type.cast(raw);
            }
            return raw == null ? null : Arrays.stream(type.getEnumConstants())
                    .filter(constant -> constant.name().equalsIgnoreCase(raw.toString())).findFirst().orElse(null);
        }

        @Override
        public List<E> choices() {
            return List.of(type.getEnumConstants());
        }

        @Override
        Object write(E value) {
            return value.name();
        }
    }

    private static final class ListValue<T> extends ConfigValue<List<? extends T>> {
        private final Predicate<Object> element;
        private final Range<Integer> size;

        ListValue(List<String> path, Supplier<List<? extends T>> defaultValue, Predicate<Object> element,
                Range<Integer> size, String comment) {
            super(path, defaultValue, comment);
            this.element = element;
            this.size = size;
        }

        @Override
        @SuppressWarnings("unchecked")
        List<? extends T> accept(@Nullable Object raw) {
            return raw instanceof List<?> list && size.contains(list.size()) && list.stream().allMatch(element)
                    ? List.copyOf((List<? extends T>) list) : null;
        }

        @Override
        public String asText() {
            return getRaw().stream().map(Object::toString).collect(Collectors.joining(", "));
        }

        @Override
        Object parse(String text) {
            return Arrays.stream(text.split(",")).map(String::trim).filter(part -> !part.isEmpty()).toList();
        }

        @Override
        Object write(List<? extends T> value) {
            return new ArrayList<>(value);
        }
    }

    /** The least and the most an option allows. */
    public record Range<V extends Comparable<? super V>>(V min, V max) {
        public static Range<Integer> of(int min, int max) {
            return new Range<>(min, max);
        }

        boolean contains(V value) {
            return value.compareTo(min) >= 0 && value.compareTo(max) <= 0;
        }
    }

    /** Collects options in the order the file lists them. */
    public static final class Builder {
        private final Map<List<String>, ConfigValue<?>> values = new LinkedHashMap<>();
        private final Map<List<String>, String> sectionComments = new LinkedHashMap<>();
        private final List<String> section = new ArrayList<>();
        private List<String> comment = List.of();

        public Builder comment(String... lines) {
            comment = List.of(lines);
            return this;
        }

        public Builder translation(String key) {
            return this;
        }

        /** Marks the next option as read at startup only, which its comment says already. */
        public Builder gameRestart() {
            return this;
        }

        public Builder worldRestart() {
            return this;
        }

        public Builder push(String name) {
            section.addAll(split(name));
            if (!comment.isEmpty()) {
                sectionComments.put(List.copyOf(section), takeComment());
            }
            return this;
        }

        public Builder pop() {
            section.removeLast();
            return this;
        }

        public Builder pop(int count) {
            for (int i = 0; i < count; i++) {
                pop();
            }
            return this;
        }

        public BooleanValue define(String name, boolean defaultValue) {
            return add(new BooleanValue(path(split(name)), () -> defaultValue, takeComment("Default: " + defaultValue)));
        }

        public IntValue defineInRange(String name, int defaultValue, int min, int max) {
            return add(new IntValue(path(split(name)), defaultValue, min, max,
                    takeComment("Default: " + defaultValue, range(min == Integer.MIN_VALUE, min, max == Integer.MAX_VALUE, max))));
        }

        public DoubleValue defineInRange(String name, double defaultValue, double min, double max) {
            return add(new DoubleValue(path(split(name)), defaultValue, min, max,
                    takeComment("Default: " + defaultValue, range(min == -Double.MAX_VALUE, min, max == Double.MAX_VALUE, max))));
        }

        public <E extends Enum<E>> EnumValue<E> defineEnum(String name, E defaultValue) {
            String allowed = Arrays.stream(defaultValue.getDeclaringClass().getEnumConstants()).map(Enum::name)
                    .collect(Collectors.joining(", "));
            return add(new EnumValue<>(path(split(name)), defaultValue, takeComment("Allowed Values: " + allowed)));
        }

        public <T> ConfigValue<List<? extends T>> defineList(List<String> name, Supplier<List<? extends T>> defaultValue,
                Supplier<T> newElement, Predicate<Object> element, Range<Integer> size) {
            return add(new ListValue<>(path(name), defaultValue, element, size, takeComment()));
        }

        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(String name, List<? extends T> defaultValue,
                Predicate<Object> element) {
            return defineList(split(name), () -> defaultValue, () -> null, element, Range.of(0, Integer.MAX_VALUE));
        }

        public ModConfigSpec build() {
            return new ModConfigSpec(new LinkedHashMap<>(values), new LinkedHashMap<>(sectionComments));
        }

        private <V extends ConfigValue<?>> V add(V value) {
            if (values.putIfAbsent(value.getPath(), value) != null) {
                throw new IllegalArgumentException("Defined twice: " + String.join(".", value.getPath()));
            }
            return value;
        }

        private List<String> path(List<String> name) {
            return Stream.concat(section.stream(), name.stream()).toList();
        }

        private static List<String> split(String name) {
            return List.of(name.split("\\."));
        }

        private static String range(boolean noMin, Number min, boolean noMax, Number max) {
            return noMax ? noMin ? "" : "Range: > " + min
                    : noMin ? "Range: < " + max : String.format(Locale.ROOT, "Range: %s ~ %s", min, max);
        }

        private String takeComment(String... more) {
            String text = Stream.concat(comment.stream(), Arrays.stream(more)).filter(line -> !line.isEmpty())
                    .map(line -> " " + line).collect(Collectors.joining("\n"));
            comment = List.of();
            return text;
        }
    }
}
