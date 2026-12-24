# HexGlyph 0.3.0 High-Preset Palette Retest

The retest used the same Minecraft for Windows client (Bedrock 26.71, protocol 2259) and Geyser Standalone 2.12.2-b1352. The test server loaded the release pack `packs/hexglyph-high.mcpack`, generated without `--exact-color`. The client ran `/hexglyph colors 1` and `/hexglyph colors 5`.

Samples came from opaque strokes on the right side of each line, excluding the background, shadows, and antialiased edges. The dark row was checked for pure black pixels in the glyph area. The old preset column was recomputed using the old pack and lookup. The previous PNG also recorded `#A548DE → #C080C0` on the client.

- [Page 1 mixed samples (PNG)](01-mixed.png)
- [Page 5 pastel samples (PNG)](05-pastels.png)

| Target | Old preset selection | New preset PNG measurement | New RGB difference |
| --- | --- | --- | --- |
| `#A548DE` | `#C080C0` | `#9249E3` | (-19, 1, 5) |
| `#0000C6` | `#0000C0` | `#1F10E0` | (31, 16, 26) |
| `#F85A3E` | `#FF8000` | `#D64D55` | (-34, -13, 23) |
| `#2AD17E` | `#00C080` | `#21C47A` | (-9, -13, -4) |
| `#2471F5` | `#0080FF` | `#187AD8` | (-12, 9, -29) |
| `#FECB34` | `#FFC000` | `#D7B81D` | (-39, -19, -23) |
| `#CD346F` | `#C00080` | `#DD166A` | (16, -30, -5) |
| `#0A121B` | `#000000` | `#000000` | (-10, -18, -27) |
| `#F5F5EE` | `#FFFFFF` | `#FFFFFF` | (10, 10, 17) |
| `#FFEBCD` | `#FFFFC0` | `#E3E7AC` | (-28, -4, -33) |
| `#FFD1DC` | `#FFC0C0` | `#E2AEE9` | (-29, -35, 13) |
| `#CEB5FF` | `#C0C0FF` | `#E2AEE9` | (20, -7, -22) |
| `#AFDBFF` | `#C0C0FF` | `#C3E7E7` | (20, 12, -24) |
| `#9CEEDC` | `#80FFC0` | `#C3E7E7` | (39, -7, 11) |
| `#CCFFB0` | `#C0FFC0` | `#E3E7AC` | (23, -24, -4) |
| `#F4F0A1` | `#FFFFC0` | `#E3E7AC` | (-17, -9, 11) |

## RGB Sampling

Both presets use 62 texture colors plus pure black and white. NumPy seed 417 produced a uniform sample of 24,000 RGB targets. The benchmark measured weighted RMS channel error to the nearest color with R, G, and B weights of 2, 4, and 3.

| Metric | Old preset | New preset |
| --- | ---: | ---: |
| Mean | 27.03 | 17.89 |
| 95th percentile | 45.07 | 25.77 |
| Sample maximum | 61.90 | 34.15 |

Mean error fell by 33.8%. Some colors moved farther from their targets, including `#0000C6` and some pinks near points in the old grid. Use `--exact-color` to reserve specific colors.
