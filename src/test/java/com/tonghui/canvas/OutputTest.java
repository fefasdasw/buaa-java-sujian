package com.tonghui.canvas;

import org.apache.pdfbox.pdmodel.PDDocument;

import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class OutputTest {
    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("tonghui-output");
        var presentation = dir.resolve("演示文稿.pptx");
        var pdf = dir.resolve("演示文稿.pdf");
        var word = dir.resolve("演示文稿.docx");
        var savedPng = dir.resolve("保存.png");
        var png = dir.resolve("当前页.png");
        try {
            SwingUtilities.invokeAndWait(() -> {
                var canvas = new TeachingCanvas();
                canvas.addRectangle(110, 120, 60, 80);
                canvas.exportPng(png.toFile());
                canvas.newPage();
                canvas.addText("第二页", 80, 80);
                canvas.save(presentation.toFile());
                canvas.save(pdf.toFile());
                canvas.save(word.toFile());
                canvas.save(savedPng.toFile());
                boolean rejected = false;
                try {
                    canvas.save(dir.resolve("不支持.bin").toFile());
                } catch (IllegalArgumentException expected) {
                    rejected = true;
                }
                if (!rejected) throw new AssertionError("legacy project format accepted");
            });
            var image = ImageIO.read(png.toFile());
            if (image.getWidth() != 1280 || image.getHeight() != 720 || image.getRGB(1279, 719) != -1)
                throw new AssertionError("wrong dimensions or background");
            boolean ink = false;
            for (int x = 108; x <= 112; x++) ink |= image.getRGB(x, 150) != -1;
            if (!ink) throw new AssertionError("rectangle not at original position");
            if (ImageIO.read(savedPng.toFile()) == null) throw new AssertionError("PNG save failed");

            try (ZipFile zip = new ZipFile(presentation.toFile())) {
                Set<String> entries = zip.stream().map(ZipEntry::getName).collect(Collectors.toSet());
                for (String required : Set.of("[Content_Types].xml", "ppt/presentation.xml",
                        "ppt/slides/slide1.xml", "ppt/slides/slide2.xml",
                        "ppt/media/image1.png", "ppt/media/image2.png")) {
                    if (!entries.contains(required))
                        throw new AssertionError("missing PPTX part: " + required);
                }
                String xml = new String(zip.getInputStream(zip.getEntry("ppt/presentation.xml"))
                        .readAllBytes(), StandardCharsets.UTF_8);
                if (xml.split("<p:sldId ", -1).length - 1 != 2)
                    throw new AssertionError("wrong slide count");
                if (ImageIO.read(zip.getInputStream(zip.getEntry("ppt/media/image1.png"))) == null)
                    throw new AssertionError("invalid embedded PNG");
            }
            try (PDDocument document = PDDocument.load(pdf.toFile())) {
                if (document.getNumberOfPages() != 2
                        || document.getPage(0).getMediaBox().getWidth() != 960
                        || document.getPage(0).getMediaBox().getHeight() != 540)
                    throw new AssertionError("wrong PDF pages or size");
            }
            try (ZipFile zip = new ZipFile(word.toFile())) {
                Set<String> entries = zip.stream().map(ZipEntry::getName).collect(Collectors.toSet());
                for (String required : Set.of("[Content_Types].xml", "word/document.xml",
                        "word/media/image1.png", "word/media/image2.png")) {
                    if (!entries.contains(required))
                        throw new AssertionError("missing Word part: " + required);
                }
                String xml = new String(zip.getInputStream(zip.getEntry("word/document.xml"))
                        .readAllBytes(), StandardCharsets.UTF_8);
                if (xml.split("<wp:anchor ", -1).length - 1 != 2
                        || xml.split("<w:br w:type=\"page\"/>", -1).length - 1 != 1)
                    throw new AssertionError("wrong Word page count");
                if (ImageIO.read(zip.getInputStream(zip.getEntry("word/media/image1.png"))) == null)
                    throw new AssertionError("invalid Word image");
            }

            var original = Files.readAllBytes(presentation);
            try {
                TeachingCanvas.writeComplete(presentation.toFile(), tmp -> {
                    Files.writeString(tmp.toPath(), "partial");
                    throw new IOException("interrupted");
                });
                throw new AssertionError("write failure swallowed");
            } catch (IOException expected) {
                if (!"interrupted".equals(expected.getMessage())) throw expected;
            }
            try (var files = Files.list(dir)) {
                if (files.count() != 5 || !Arrays.equals(original, Files.readAllBytes(presentation)))
                    throw new AssertionError("original changed or temporary file left over");
            }
            System.out.println("PASS: PPTX/PDF/Word/PNG export, multi-page content, interrupted save, cleanup");
        } finally {
            try (var files = Files.list(dir)) {
                for (var path : files.toList()) Files.deleteIfExists(path);
            }
            Files.deleteIfExists(dir);
        }
    }
}
