package hexglyph;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipFile;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.TranslationArgument;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

final class GlyphPalette {
    private record Swatch(int start, TextColor tint, int rgb) {}

    private final Map<Integer, Integer> offsets;
    private final List<Swatch> swatches;

    private GlyphPalette(Map<Integer, Integer> offsets, List<Swatch> swatches) {
        this.offsets = Map.copyOf(offsets);
        this.swatches = List.copyOf(swatches);
    }

    static GlyphPalette read(Path pack) throws IOException {
        String table;
        try (ZipFile zip = new ZipFile(pack.toFile())) {
            var entry = zip.getEntry("hexglyph.tsv");
            if (entry == null || entry.getSize() < 1 || entry.getSize() > 65536) {
                throw new IOException("Missing or invalid hexglyph.tsv");
            }
            try (var input = zip.getInputStream(entry)) {
                table = new String(input.readNBytes(65537), StandardCharsets.US_ASCII);
            }
        }

        Map<Integer, Integer> offsets = new HashMap<>();
        List<Swatch> swatches = new ArrayList<>();
        swatches.add(new Swatch(0, NamedTextColor.BLACK, 0x000000));
        swatches.add(new Swatch(0, NamedTextColor.WHITE, 0xFFFFFF));
        for (String line : table.lines().toList()) {
            String[] fields = line.split("\t");
            switch (fields[0]) {
                case "chars" -> {
                    if (fields[1].length() % 6 != 0 || !offsets.isEmpty()) {
                        throw new IOException("Invalid character table");
                    }
                    for (int i = 0; i < fields[1].length(); i += 6) {
                        offsets.put(hex(fields[1].substring(i, i + 6)), i / 6);
                    }
                }
                case "texture" -> swatches.add(new Swatch(hex(fields[1]), NamedTextColor.WHITE, hex(fields[2])));
                default -> throw new IOException("Unknown palette row");
            }
        }
        if (offsets.isEmpty() || swatches.size() < 3) {
            throw new IOException("Empty glyph palette");
        }
        for (Swatch swatch : swatches) {
            if (swatch.start != 0 &&
                    (swatch.start < 0xE200 || swatch.start + offsets.size() > 0xF900)) {
                throw new IOException("Texture row is outside the glyph range");
            }
        }
        return new GlyphPalette(offsets, swatches);
    }

    private static int hex(String value) {
        return Integer.parseInt(value, 16);
    }

    private static int channel(int rgb, int shift) {
        return rgb >>> shift & 255;
    }

    private static int distance(int first, int second) {
        int red = channel(first, 16) - channel(second, 16);
        int green = channel(first, 8) - channel(second, 8);
        int blue = channel(first, 0) - channel(second, 0);
        return 2 * red * red + 4 * green * green + 3 * blue * blue;
    }

    private Swatch nearest(int rgb) {
        Swatch best = swatches.getFirst();
        int error = distance(rgb, best.rgb);
        for (Swatch candidate : swatches) {
            int candidateError = distance(rgb, candidate.rgb);
            if (candidateError < error) {
                best = candidate;
                error = candidateError;
                if (error == 0) {
                    break;
                }
            }
        }
        return best;
    }

    int displayedRgb(int target) {
        return nearest(target).rgb;
    }

    String debugSample() {
        int glyph = offsets.containsKey((int) 'H') ? 'H' : offsets.keySet().stream()
                .min(Integer::compareTo).orElseThrow();
        return Character.toString(glyph).repeat(9);
    }

    Component rewrite(Component component) {
        return rewrite(component, null, false, 0, new HashMap<>());
    }

    private Component rewrite(Component component, TextColor inherited, boolean obfuscated,
                              int depth, Map<Integer, Swatch> colors) {
        if (depth >= 30) {
            return component;
        }
        TextColor color = component.color() == null ? inherited : component.color();
        TextDecoration.State state = component.decoration(TextDecoration.OBFUSCATED);
        boolean hideGlyph = state == TextDecoration.State.TRUE ||
                (state == TextDecoration.State.NOT_SET && obfuscated);

        Component result = component;
        if (component instanceof TextComponent text && color != null && !hideGlyph
                && !(color instanceof NamedTextColor) && text.content().indexOf('\u00a7') < 0
                && text.content().codePoints().anyMatch(offsets::containsKey)) {
            Swatch swatch = colors.computeIfAbsent(color.value(), this::nearest);
            result = text.content("").children(List.of());
            result = appendRuns(result, text.content(), swatch);
        } else if (component instanceof TranslatableComponent translated && !translated.arguments().isEmpty()) {
            List<TranslationArgument> arguments = new ArrayList<>();
            for (TranslationArgument argument : translated.arguments()) {
                if (argument.value() instanceof Component value) {
                    arguments.add(TranslationArgument.component(rewrite(value, color, hideGlyph, depth + 1, colors)));
                } else {
                    arguments.add(argument);
                }
            }
            result = translated.arguments(arguments);
        }

        List<Component> children = new ArrayList<>();
        if (component instanceof TextComponent && result != component) {
            children.addAll(result.children());
        }
        for (Component child : component.children()) {
            children.add(rewrite(child, color, hideGlyph, depth + 1, colors));
        }
        return result.children(children);
    }

    private Component appendRuns(Component root, String content, Swatch swatch) {
        StringBuilder run = new StringBuilder();
        boolean covered = false;
        for (int index = 0; index < content.length();) {
            int point = content.codePointAt(index);
            index += Character.charCount(point);
            Integer offset = offsets.get(point);
            boolean nextCovered = offset != null || Character.isWhitespace(point) && covered;
            if (nextCovered != covered && !run.isEmpty()) {
                root = root.append(Component.text(run.toString()).color(covered ? swatch.tint : null));
                run.setLength(0);
            }
            covered = nextCovered;
            run.appendCodePoint(offset != null && swatch.start != 0 ? swatch.start + offset : point);
        }
        return root.append(Component.text(run.toString()).color(covered ? swatch.tint : null));
    }
}

