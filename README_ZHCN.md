# HexGlyph

[English](README.md) | 简体中文

在 Geyser 向基岩客户端转发聊天时，把带 RGB 色值的字符替换为资源包的彩色字形。扩展为字形使用中性的白色色码，并直接按贴图 RGB 选色。默认覆盖 ASCII 可见字符，空格和其它未收录的字符沿用正常文本。

<img width="2560" height="1400" alt="image" src="https://github.com/user-attachments/assets/93e737da-63aa-4302-a812-48bd0652efde" />

## 安装

1. 把项目根目录的 `HexGlyph.jar` 放到 Geyser 的 `extensions` 目录。
2. 从 `packs` 选一个包，复制为 `extensions/hexglyph/active.mcpack`。各档共享字形码位，同时只启用一档。
3. 在 Geyser 配置中开启 `force-resource-packs: true`，完整重启 Geyser，让基岩玩家重新连接并加载资源包。Geyser 2.12 的配置把该项放在 `gameplay` 下。

扩展会随玩家连接下发所选资源包，并自动处理 Java 系统聊天、伪装聊天和含有彩色显示组件的玩家聊天。普通 Java 玩家仍由 Java 服务器直接发送。记分板、物品名和告示牌走其它转换路径。扩展使用 Geyser 内部聊天转换器接口，更新 Geyser 时需要重新验证。

## 生成字体包

```powershell
python -m pip install -r requirements.txt
python generate_packs.py
python generate_packs.py --precision ultra
python generate_packs.py --precision 48
python generate_packs.py --precision medium --exact-color F85A3E
python generate_packs.py --precision medium --font 'C:\Windows\Fonts\msyh.ttc' --chars-file chars.txt --out packs-cn
```

`chars.txt` 是 UTF-8 字符清单，会替换默认字符集。自定义字体需要覆盖清单里的字。高档默认 94 个字符；每增加一组纹理色，每个字符需要一个新的私用码位。每个精度可用的字符上限取决于纹理色数量，生成器会报告超限。

| 精度参数 | 预染色数量 |
| --- | ---: |
| `low` | 6 |
| `medium` | 25 |
| `high` | 62 |
| `ultra` | 93，默认覆盖字母、数字和 `#` |
| 整数，例如 `48` | 指定数量，输出 `hexglyph-48.mcpack` |

`--precision` 可重复传入，省略时生成四种预设。默认 94 个 ASCII 可见字符最多容纳 62 种预染色。超精度包将码位优先给 63 个常用字符，其他字符沿用原版字形和色码。自定义档位若需 62 色以上，可缩小 `--chars-file` 的字符集，释放私用码位。黑色和白色可直接通过原版字形显示，不占预染色预算。

生成器用加权 RGB 聚类把有限的色项分配到整个 RGB 色域，权重为 R=2、G=4、B=3，扩展也使用同一误差函数查找最接近的贴图色。每个 `--exact-color RRGGBB` 都会在聚类中作为固定色保留，并占用一个预染色名额。基岩版 Windows 的聊天测试显示私用字形使用贴图原色。截图应采样不透明的笔画中心，避开阴影和抗锯齿。

生成器使用 U+E200–U+F8FF 范围，保留原版 E0、E1 字形页。若服务器已有字体或表情包，请检查两个包是否使用相同页。替换档位后需重新连接。使用掩码字形也会改变对应字符的外观及字宽，建议用 Mojangles 测试。用替代字体（例如 Noto Sans）的界面需单独验证。升级到 0.3.0 时请同时替换 JAR 和字体包，重启 Geyser 后让客户端重新连接。

## 调试指令

基岩玩家执行 `/hexglyph colors [1-8]`。每页 8 个样本，以 `目标 HEX -> 贴图 HEX` 标注，再通过正常的 HexGlyph 字形转换显示色样。第 1 页为混合样本，第 2–8 页覆盖高饱和、灰阶、浅色与深色等颜色。命令只向执行玩家发消息。

执行 `/hexglyph sweep` 会一次输出 497 个自着色的 HEX 标签。先显示从 `#000000 #101010 #202020` 开始的灰阶，再覆盖 24 个色相、4 档饱和度和 5 档亮度。每行最多 8 个标签，使用当前字体包的真实映射。

命令需要 `hexglyph.command.colors`。在 Geyser Standalone 的隔离测试实例里，可将该权限加到 `permissions.yml` 的 `default-permissions`。使用权限插件的平台可单独给开发者授予这一权限。

## 构建和验证

用 JDK 21 与 Geyser Standalone JAR 编译。

```powershell
.\build-extension.ps1 -GeyserJar 'E:\path\to\Geyser-Standalone.jar'
```

在 Java 后端执行以下命令，然后在基岩客户端检查聊天中的英文字形、贴图颜色和中文回退。

```mcfunction
tellraw @a [{"text":"HexGlyph Blue","color":"#0000C6"},{"text":" 中文 "},{"text":"Orange","color":"#F85A3E"}]
```

客户端实测见[资源包下发和颜色取样](client-test/results.md)与[高精度调色板对比](client-test/palette/results.md)（英文）。
