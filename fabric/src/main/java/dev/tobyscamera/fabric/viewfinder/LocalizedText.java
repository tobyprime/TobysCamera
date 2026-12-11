package dev.tobyscamera.fabric.viewfinder;

import java.util.Arrays;
import java.util.IllegalFormatException;
import java.util.Locale;
import java.util.Objects;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;

/**
 * A translation key plus arguments formatted with {@link String#format}.
 *
 * <p>Vanilla translatable components only understand {@code %s}; camera messages use numeric
 * patterns such as {@code %d} and {@code %.1f}, so they are resolved against the active language and
 * formatted here. Formatting uses {@link Locale#ROOT} so decimals always render with a dot.
 */
public record LocalizedText(String key, Object... args) {
    public LocalizedText {
        Objects.requireNonNull(key, "key");
        args = args == null ? new Object[0] : args.clone();
    }

    @Override
    public Object[] args() { return args.clone(); }

    public Component toComponent() {
        return Component.literal(format(Language.getInstance().getOrDefault(key)));
    }

    /** Formats {@code template}; a translation with a broken pattern falls back to its raw text. */
    public String format(String template) {
        return formatTemplate(template, args);
    }

    static String formatTemplate(String template, Object... args) {
        try {
            return String.format(Locale.ROOT, template, args);
        } catch (IllegalFormatException exception) {
            return template;
        }
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof LocalizedText text && key.equals(text.key) && Arrays.equals(args, text.args);
    }

    @Override
    public int hashCode() { return 31 * key.hashCode() + Arrays.hashCode(args); }

    @Override
    public String toString() { return key + Arrays.toString(args); }
}
