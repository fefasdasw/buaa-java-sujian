package com.tonghui.ui;

import java.io.*;
import java.nio.file.*;
import java.util.*;

final class SlideImport {
    private SlideImport() {}

    static List<byte[]> convert(File file) throws IOException, InterruptedException {
        if (!file.isFile() || !file.getName().toLowerCase(Locale.ROOT).endsWith(".pptx"))
            throw new IOException("请选择 .pptx 文件");
        Path dir = Files.createTempDirectory("tonghui-slides-");
        try {
            int result = OfficeConvertWorker.convertPowerPoint(file, dir.toFile());
            if (result == 40) throw new IOException("每次最多导入 40 页");
            if (result != 0) throw new IOException("请检查文件能否用 PowerPoint 或 WPS 正常打开");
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
