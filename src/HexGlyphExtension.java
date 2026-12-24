package hexglyph;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.util.HSVLike;
import org.geysermc.event.subscribe.Subscribe;
import org.geysermc.geyser.api.command.Command;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.geyser.api.event.bedrock.SessionDisconnectEvent;
import org.geysermc.geyser.api.event.bedrock.SessionLoadResourcePacksEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineCommandsEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserPostInitializeEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserRegisterPermissionsEvent;
import org.geysermc.geyser.api.extension.Extension;
import org.geysermc.geyser.api.pack.PackCodec;
import org.geysermc.geyser.api.pack.ResourcePack;
import org.geysermc.geyser.api.pack.option.ResourcePackOption;
import org.geysermc.geyser.api.util.TriState;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.protocol.PacketTranslator;
import org.geysermc.geyser.translator.text.MessageTranslator;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundDisguisedChatPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundPlayerChatPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundSystemChatPacket;

public final class HexGlyphExtension implements Extension {
    private record Profile(ResourcePack pack, GlyphPalette palette) {}

    private static final String COLOR_PERMISSION = "hexglyph.command.colors";
    private static final int SWEEP_COLUMNS = 8;
    private static final int[][] DEBUG_COLORS = {
        {0xA548DE, 0x0000C6, 0xF85A3E, 0x2AD17E, 0x2471F5, 0xFECB34, 0xCD346F, 0x0A121B},
        {0xFF0000, 0xFF8000, 0xFFFF00, 0x80FF00, 0x00FF00, 0x00FF80, 0x00FFFF, 0x0080FF},
        {0x0000FF, 0x8000FF, 0xFF00FF, 0xFF0080, 0x800000, 0x008000, 0x000080, 0x008080},
        {0x080808, 0x181818, 0x303030, 0x505050, 0x707070, 0x909090, 0xB0B0B0, 0xE0E0E0},
        {0xF5F5EE, 0xFFEBCD, 0xFFD1DC, 0xCEB5FF, 0xAFDBFF, 0x9CEEDC, 0xCCFFB0, 0xF4F0A1},
        {0x371C4B, 0x462435, 0x664622, 0x334D29, 0x175459, 0x17375D, 0x38445A, 0x63576C},
        {0xED3B3B, 0xB76332, 0xCC9F28, 0x64A03A, 0x118C55, 0x11BDA2, 0x457DB2, 0x5745A7},
        {0xD865A7, 0xEB6F92, 0xB44F60, 0xBA8691, 0xDBC4A9, 0x748E6E, 0x738C9F, 0x857DA2}
    };

    private final Set<GeyserConnection> offered = ConcurrentHashMap.newKeySet();
    private volatile Profile profile;

    @Subscribe
    public void registerPermissions(GeyserRegisterPermissionsEvent event) {
        event.register(COLOR_PERMISSION, TriState.NOT_SET);
    }

    @Subscribe
    public void commands(GeyserDefineCommandsEvent event) {
        event.register(Command.<GeyserSession>builder(this)
                .source(GeyserSession.class)
                .name("colors")
                .description("Show a page of HexGlyph RGB calibration samples")
                .permission(COLOR_PERMISSION)
                .playerOnly(true)
                .bedrockOnly(true)
                .executor((session, command, args) -> showColors(session, args))
                .build());
        event.register(Command.<GeyserSession>builder(this)
                .source(GeyserSession.class)
                .name("sweep")
                .description("Print a large sweep of self-colored HEX labels")
                .permission(COLOR_PERMISSION)
                .playerOnly(true)
                .bedrockOnly(true)
                .executor((session, command, args) -> showSweep(session, args))
                .build());
    }

    private GlyphPalette activePalette(GeyserSession session) {
        Profile current = profile;
        if (current == null || !offered.contains(session)
                || !session.getGeyser().config().gameplay().forceResourcePacks()) {
            session.sendMessage("HexGlyph requires an active font pack for this connection.");
            return null;
        }
        return current.palette();
    }

    private void showColors(GeyserSession session, String[] args) {
        GlyphPalette palette = activePalette(session);
        if (palette == null) {
            return;
        }
        int page = 1;
        if (args.length == 1) {
            try {
                page = Integer.parseInt(args[0]);
            } catch (NumberFormatException ignored) {
                page = 0;
            }
        }
        if (args.length > 1 || page < 1 || page > DEBUG_COLORS.length) {
            session.sendMessage("Usage: /hexglyph colors [1-" + DEBUG_COLORS.length + "]");
            return;
        }
        String sample = palette.debugSample();
        session.sendMessage("HexGlyph " + page + "/" + DEBUG_COLORS.length + "  target -> texture");
        for (int target : DEBUG_COLORS[page - 1]) {
            String label = "#%06X -> #%06X  ".formatted(target, palette.displayedRgb(target));
            Component message = Component.text(label)
                    .append(Component.text(sample, TextColor.color(target)));
            sendColorLine(session, palette, message);
        }
    }

    private void showSweep(GeyserSession session, String[] args) {
        if (args.length != 0) {
            session.sendMessage("Usage: /hexglyph sweep");
            return;
        }
        GlyphPalette palette = activePalette(session);
        if (palette == null) {
            return;
        }
        for (Component line : sweepLines()) {
            sendColorLine(session, palette, line);
        }
    }

    static List<Component> sweepLines() {
        List<TextColor> colors = new ArrayList<>();
        for (int gray = 0; gray < 256; gray += 16) {
            colors.add(TextColor.color(gray, gray, gray));
        }
        colors.add(TextColor.color(0xFFFFFF));
        for (int hue = 0; hue < 24; hue++) {
            for (int saturation = 1; saturation <= 4; saturation++) {
                for (int value = 1; value <= 5; value++) {
                    colors.add(TextColor.color(HSVLike.hsvLike(hue / 24f, saturation / 4f, value / 5f)));
                }
            }
        }

        List<Component> lines = new ArrayList<>();
        for (int start = 0; start < colors.size(); start += SWEEP_COLUMNS) {
            var line = Component.text();
            int end = Math.min(start + SWEEP_COLUMNS, colors.size());
            for (int i = start; i < end; i++) {
                if (i > start) {
                    line.append(Component.space());
                }
                TextColor color = colors.get(i);
                line.append(Component.text("#%06X".formatted(color.value()), color));
            }
            lines.add(line.build());
        }
        return lines;
    }

    private static void sendColorLine(GeyserSession session, GlyphPalette palette, Component line) {
        session.sendMessage(MessageTranslator.convertMessage(palette.rewrite(line), session.locale()));
    }

    @Subscribe
    public void initialize(GeyserPostInitializeEvent event) {
        Path file = dataFolder().resolve("active.mcpack");
        if (!Files.isRegularFile(file)) {
            logger().warning("HexGlyph is inactive. Copy a generated pack to " + file);
            return;
        }

        try {
            Profile loaded = new Profile(ResourcePack.create(PackCodec.path(file)), GlyphPalette.read(file));
            wrap(ClientboundSystemChatPacket.class, packet -> packet.withContent(rewrite(packet.getContent())));
            wrap(ClientboundDisguisedChatPacket.class, packet -> packet.withMessage(rewrite(packet.getMessage())));
            wrap(ClientboundPlayerChatPacket.class, packet -> packet.getUnsignedContent() == null
                    ? packet : packet.withUnsignedContent(rewrite(packet.getUnsignedContent())));
            profile = loaded;
            logger().info("HexGlyph ready. The pack is offered when force-resource-packs is enabled.");
        } catch (Exception exception) {
            logger().error("Cannot initialize HexGlyph", exception);
        }
    }

    @Subscribe
    public void offer(SessionLoadResourcePacksEvent event) {
        Profile current = profile;
        if (current != null && event.connection() instanceof GeyserSession session
                && session.getGeyser().config().gameplay().forceResourcePacks()) {
            event.register(current.pack(), new ResourcePackOption<?>[0]);
            offered.add(session);
        }
    }

    @Subscribe
    public void disconnect(SessionDisconnectEvent event) {
        offered.remove(event.connection());
    }

    private Component rewrite(Component message) {
        return profile.palette().rewrite(message);
    }

    @SuppressWarnings("unchecked")
    private <P extends Packet> void wrap(Class<P> type, UnaryOperator<P> rewrite) {
        var registry = Registries.JAVA_PACKET_TRANSLATORS;
        var previous = (PacketTranslator<P>) registry.get(type);
        if (previous == null) {
            throw new IllegalStateException("Missing Geyser translator for " + type.getSimpleName());
        }

        registry.register(type, new PacketTranslator<P>() {
            @Override
            public void translate(GeyserSession session, P packet) {
                if (profile != null && offered.contains(session)
                        && session.getGeyser().config().gameplay().forceResourcePacks()) {
                    packet = rewrite.apply(packet);
                }
                previous.translate(session, packet);
            }

            @Override
            public boolean shouldExecuteInEventLoop() {
                return previous.shouldExecuteInEventLoop();
            }
        });
    }
}

