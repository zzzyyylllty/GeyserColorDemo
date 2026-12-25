# HexGlyph

English | [简体中文](README_ZHCN.md)

HexGlyph is a Geyser extension that brings a larger chat color palette to Bedrock Edition. It replaces eligible characters in RGB-colored Java chat with precolored glyphs from a Bedrock resource pack. Each glyph uses the texture color closest to the requested RGB value. Spaces and characters outside the pack's character set use normal text rendering.

<img width="2560" height="1400" alt="image" src="https://github.com/user-attachments/assets/3e69b210-2679-4342-9936-b2ebb26f16c7" />


## Installation

1. Copy `HexGlyph.jar` into your Geyser `extensions` directory.
2. Choose a pack from `packs` and copy it to `extensions/hexglyph/active.mcpack`. Load one HexGlyph pack at a time because the presets share glyph code points.
3. In the Geyser configuration, set `gameplay.force-resource-packs` to `true` and restart Geyser. Bedrock players receive the pack when they reconnect.

HexGlyph processes Java system chat, disguised chat, and player chat that includes an unsigned display component. Java players continue to receive chat directly from the Java server. Scoreboards, item names, and signs use separate translation paths. HexGlyph uses Geyser's internal chat translators, so check compatibility when updating Geyser.

## Generate font packs

```powershell
python -m pip install -r requirements.txt
python generate_packs.py
python generate_packs.py --precision ultra
python generate_packs.py --precision 48
python generate_packs.py --precision medium --exact-color F85A3E
python generate_packs.py --precision medium --font 'C:\Windows\Fonts\msyh.ttc' --chars-file chars.txt --out packs-cn
```

| Precision | Precolored values | Default character set |
| --- | ---: | --- |
| `low` | 6 | 94 visible ASCII characters |
| `medium` | 25 | 94 visible ASCII characters |
| `high` | 62 | 94 visible ASCII characters |
| `ultra` | 93 | English letters, digits, and `#` |
| An integer such as `48` | The requested count | 94 visible ASCII characters |

Repeat `--precision` to generate multiple packs. Omitting it generates all four presets. A numeric precision such as `48` produces `hexglyph-48.mcpack`.

Use `--chars-file` with a UTF-8 character list to replace the default character set. The selected font must contain those characters. Each precolored value needs one private-use code point per character, so a smaller character set allows a larger palette. Pure black and white can use native glyphs and take no texture slots.

The generator uses weighted RGB clustering to distribute colors across the RGB space. The generator and extension both weight R, G, and B by 2, 4, and 3, respectively. Each `--exact-color RRGGBB` reserves a palette entry for the specified color.

HexGlyph uses U+E200 through U+F8FF, leaving the vanilla E0 and E1 glyph pages available. Check for overlapping pages if your server already uses a font or emoji pack. Custom glyphs can change letter shapes and widths. Test with Mojangles, and validate any alternate client font separately. To upgrade from an older pack format, replace both the JAR and the pack, restart Geyser, and reconnect.

## Debug commands

Both commands send output only to the Bedrock player who runs them.

| Command | Output |
| --- | --- |
| `/hexglyph colors [1-8]` | Eight samples per page, labeled with the target HEX and selected texture HEX. The pages cover mixed colors, saturated colors, grays, pastels, and dark colors. |
| `/hexglyph sweep` | 497 self-colored HEX labels, eight per line. Starts with `#000000 #101010 #202020` and continues through 24 hues, four saturation levels, and five brightness levels. |

Both commands require `hexglyph.command.colors`. In a standalone test instance, add it under `default-permissions` in Geyser's `permissions.yml`. On a platform with a permissions plugin, grant the permission to the developers who need it.

## Build and verify

Build with JDK 21 and a Geyser Standalone JAR.

```powershell
.\build-extension.ps1 -GeyserJar 'E:\path\to\Geyser-Standalone.jar'
```

Run the following on the Java backend and check the glyphs, displayed colors, and fallback characters in Bedrock chat. When sampling a screenshot, use opaque stroke interiors and avoid shadows and antialiased edges.

```mcfunction
tellraw @a [{"text":"HexGlyph Blue","color":"#0000C6"},{"text":" \u4e2d\u6587 "},{"text":"Orange","color":"#F85A3E"}]
```

See the [pack delivery and color measurements](client-test/results.md) and the [high-preset palette comparison](client-test/palette/results.md) for client test results.
