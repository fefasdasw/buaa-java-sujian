$ErrorActionPreference = 'Stop'
Push-Location (Split-Path $PSScriptRoot)
try {
    $build = "out/lan-$(Get-Date -Format yyyyMMdd-HHmmss)"
    $inputDir = "$build/input"
    New-Item -ItemType Directory -Path $inputDir | Out-Null
    $jdk = Split-Path (Get-Command jpackage.exe).Source
    $sources = (Get-ChildItem src/main/java/com/tonghui -Recurse -Filter *.java).FullName
    Copy-Item 'release/JHotDraw Draw.jar' "$inputDir/jhotdraw.jar"
    Copy-Item 'release/pdfbox-2.0.31.jar' "$inputDir/pdfbox-2.0.31.jar"
    Copy-Item 'release/fontbox-2.0.31.jar' "$inputDir/fontbox-2.0.31.jar"
    Copy-Item 'release/commons-logging-1.2.jar' "$inputDir/commons-logging-1.2.jar"
    & "$jdk/javac.exe" --release 17 -encoding UTF-8 -cp "$inputDir/*" -d "$build/classes" $sources
    if ($LASTEXITCODE) { throw 'Compilation failed' }
    & "$jdk/jar.exe" --create --file "$inputDir/tonghui.jar" -C "$build/classes" .
    if ($LASTEXITCODE) { throw 'Jar failed' }
    & "$jdk/jpackage.exe" --type app-image --name TonghuiTest --input $inputDir --dest $build --main-jar tonghui.jar --main-class com.tonghui.ui.TonghuiApp --add-modules java.desktop,java.logging,java.prefs,java.xml,jdk.localedata,jdk.charsets
    if ($LASTEXITCODE) { throw 'Packaging failed' }
    Compress-Archive -Path "$build/TonghuiTest" -DestinationPath "$build/TonghuiTest.zip"
    Get-Item "$build/TonghuiTest.zip" | Select-Object FullName,Length | Format-List
} finally {
    Pop-Location
}
