param([string]$GeyserJar = "$PSScriptRoot/build/Geyser-Standalone.jar")
$ErrorActionPreference = 'Stop'
if (!(Test-Path -LiteralPath $GeyserJar -PathType Leaf)) {
    throw 'Supply a Geyser Standalone JAR using -GeyserJar.'
}
$GeyserJar = (Resolve-Path -LiteralPath $GeyserJar).Path
$classes = Join-Path $PSScriptRoot 'build/extension-classes'
$source = Join-Path $PSScriptRoot 'src'
New-Item -ItemType Directory -Force $classes | Out-Null
javac --release 21 -proc:none -encoding UTF-8 -cp $GeyserJar -d $classes "$source/GlyphPalette.java" "$source/HexGlyphExtension.java"
if ($LASTEXITCODE -ne 0) { throw "javac exited with $LASTEXITCODE" }
jar --create --file "$PSScriptRoot/HexGlyph.jar" -C $classes hexglyph -C $source extension.yml
if ($LASTEXITCODE -ne 0) { throw "jar exited with $LASTEXITCODE" }

