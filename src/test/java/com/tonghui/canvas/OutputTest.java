package com.tonghui.canvas;

import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;

public final class OutputTest {
    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("tonghui-output");
        var project = dir.resolve("原工程.thui");
        var png = dir.resolve("当前页.png");
        try {
            SwingUtilities.invokeAndWait(() -> {
                var canvas = new TeachingCanvas();
                canvas.addRectangle(110, 120, 60, 80);
                canvas.save(project.toFile());
                canvas.exportPng(png.toFile());
            });
            var image = ImageIO.read(png.toFile());
            if (image.getWidth() != 1280 || image.getHeight() != 720 || image.getRGB(1279, 719) != -1)
                throw new AssertionError("wrong dimensions or background");
            boolean ink = false;
            for (int x = 108; x <= 112; x++) ink |= image.getRGB(x, 150) != -1;
            if (!ink) throw new AssertionError("rectangle not at original position");
            var original = Files.readAllBytes(project);
            try {
                TeachingCanvas.writeComplete(project.toFile(), tmp -> {
                    Files.writeString(tmp.toPath(), "partial");
                    throw new IOException("interrupted");
                });
                throw new AssertionError("write failure swallowed");
            } catch (IOException expected) {
                if (!"interrupted".equals(expected.getMessage())) throw expected;
            }
            try (var files = Files.list(dir)) {
                if (files.count() != 2 || !Arrays.equals(original, Files.readAllBytes(project)))
                    throw new AssertionError("original changed or temporary file left over");
            }
            System.out.println("PASS: full page, original coordinates, interrupted save, cleanup");
        } finally {
            Files.deleteIfExists(project);
            Files.deleteIfExists(png);
            Files.deleteIfExists(dir);
        }
    }
}
