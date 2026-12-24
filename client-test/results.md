# HexGlyph Bedrock Client Validation

The test used Minecraft for Windows 26.71 (protocol 2259), Geyser Standalone 2.12.2-b1352, and a Java 26.3 backend. The resource pack was configured only in the Geyser extension directory. After reconnecting, the client displayed glyphs at code points assigned by the new pack, confirming server delivery.

## Original Mapping

The same blue glyph measured `#0000FF` on its opaque strokes under both `§f` and `§u`. This client used the texture color for private-use glyphs in chat. The original lookup assumed the color code multiplied the texture RGB.

| Target HEX | Original measurement |
| --- | --- |
| `#0000C6` | `#0000FF` |
| `#F85A3E` | `#FFFFC0` |
| `#2AD17E` | `#80C080` |

[Original screenshot](baseline-crop.png)

## 0.2.0 Retest

The lookup uses texture colors directly. The retest pack included the first three target colors. The fourth tested nearest-color selection. The most frequent color among the sampled glyph strokes occurred 420 times in each row.

| Target HEX | Retest measurement | RGB difference (measured minus target) |
| --- | --- | --- |
| `#0000C6` | `#0000C6` | (0, 0, 0) |
| `#F85A3E` | `#F85A3E` | (0, 0, 0) |
| `#2AD17E` | `#2AD17E` | (0, 0, 0) |
| `#A548DE` | `#C080C0` | (+27, +56, -30) |

The [retest screenshot](fixed-crop.png) shows the results. The [retest pack](hexglyph-high.mcpack) is separate from the default high preset.
