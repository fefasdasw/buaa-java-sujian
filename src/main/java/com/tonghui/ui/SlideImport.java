package com.tonghui.ui;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

final class SlideImport {
    private SlideImport() {}

    // File paths are environment values, not interpolated into PowerShell source.
    private static final String EXPORT = """
            $ErrorActionPreference='Stop'
            try { $app=New-Object -ComObject PowerPoint.Application }
            catch { $app=New-Object -ComObject KWPP.Application }
            $deck=$app.Presentations.Open($env:TH_SOURCE,-1,0,0)
            try {
                if ($deck.Slides.Count -gt 40) { exit 40 }
                $ratio=$deck.PageSetup.SlideWidth / $deck.PageSetup.SlideHeight
                $w=[int][Math]::Min(1280.0,720.0*$ratio)
                $h=[int]($w/$ratio)
                for ($i=1; $i -le $deck.Slides.Count; $i++) {
                    $path=Join-Path $env:TH_OUT ('{0:D3}.png' -f $i)
                    $deck.Slides.Item($i).Export($path,'PNG',$w,$h)
                }
            } finally { $deck.Close() }
            """;

    static List<byte[]> convert(File file) throws IOException, InterruptedException {
        if (!file.isFile() || !file.getName().toLowerCase(Locale.ROOT).endsWith(".pptx"))
            throw new IOException("请选择 .pptx 文件");
        Path dir = Files.createTempDirectory("tonghui-slides-");
        try {
            ProcessBuilder builder = new ProcessBuilder("powershell.exe", "-NoProfile",
                    "-NonInteractive", "-Sta", "-Command", EXPORT);
            builder.environment().put("TH_SOURCE", file.getAbsolutePath());
            builder.environment().put("TH_OUT", dir.toString());
            Process process = builder.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            try {
                if (!process.waitFor(120, TimeUnit.SECONDS)) throw new IOException("转换超时，请分段导入");
                if (process.exitValue() == 40) throw new IOException("每次最多导入 40 页");
                if (process.exitValue() != 0) throw new IOException("请检查文件能否用 PowerPoint 或 WPS 正常打开");
            } finally {
                if (process.isAlive()) process.destroyForcibly();
            }
            List<byte[]> slides = new ArrayList<>();
            try (var files = Files.list(dir)) {
                for (Path path : files.sorted().toList()) {
                    byte[] bytes = Files.readAllBytes(path);
                    if (javax.imageio.ImageIO.read(new ByteArrayInputStream(bytes)) == null)
                        throw new IOException("第 " + (slides.size() + 1) + " 页转换失败");
                    slides.add(bytes);
                }
            }
            if (slides.isEmpty()) throw new IOException("未能读取幻灯片");
            return slides;
        } finally {
            try (var files = Files.list(dir)) {
                for (Path path : files.toList()) Files.deleteIfExists(path);
            }
            Files.deleteIfExists(dir);
        }
    }
}
