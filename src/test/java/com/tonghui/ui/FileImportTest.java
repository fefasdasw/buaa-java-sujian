package com.tonghui.ui;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class FileImportTest {
    public static void main(String[] args) throws Exception {
        if (args.length > 0) {
            for (String arg : args) {
                List<byte[]> pages = FileImport.convert(new File(arg));
                for (byte[] page : pages) {
                    if (ImageIO.read(new ByteArrayInputStream(page)) == null)
                        throw new AssertionError("invalid page image: " + arg);
                }
                System.out.println(new File(arg).getName() + " -> " + pages.size() + " page(s)");
            }
            return;
        }
        Path dir = Files.createTempDirectory("tonghui-import-test-");
        try {
            Path png = dir.resolve("sample.png");
            BufferedImage source = new BufferedImage(320, 180, BufferedImage.TYPE_INT_RGB);
            source.getGraphics().setColor(Color.WHITE);
            source.getGraphics().fillRect(0, 0, 320, 180);
            ImageIO.write(source, "png", png.toFile());
            List<byte[]> pngPages = FileImport.convert(png.toFile());
            if (pngPages.size() != 1
                    || ImageIO.read(new java.io.ByteArrayInputStream(pngPages.get(0))).getWidth() != 320)
                throw new AssertionError("PNG import");
            var imported = new com.tonghui.canvas.TeachingCanvas();
            imported.appendSlides(List.of(pngPages.get(0), pngPages.get(0)));
            if (imported.pageCount() != 2 || imported.currentPage() != 0
                    || imported.getDrawingView().getDrawing().getChildCount() != 1)
                throw new AssertionError("import did not reuse the initial blank page");
            var existing = new com.tonghui.canvas.TeachingCanvas();
            existing.addRectangle(0, 0, 40, 40);
            existing.appendSlides(List.of(pngPages.get(0), pngPages.get(0)));
            if (existing.pageCount() != 3 || existing.currentPage() != 1)
                throw new AssertionError("import did not preserve existing content");

            Path pdf = dir.resolve("sample.pdf");
            try (PDDocument document = new PDDocument()) {
                for (int i = 0; i < 2; i++) {
                    PDPage page = new PDPage(PDRectangle.LETTER);
                    document.addPage(page);
                    try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                        content.beginText();
                        content.setFont(PDType1Font.HELVETICA, 24);
                        content.newLineAtOffset(72, 700);
                        content.showText("Page " + (i + 1));
                        content.endText();
                    }
                }
                document.save(pdf.toFile());
            }
            List<byte[]> pdfPages = FileImport.convert(pdf.toFile());
            if (pdfPages.size() != 2 || ImageIO.read(new java.io.ByteArrayInputStream(pdfPages.get(0))) == null)
                throw new AssertionError("PDF import");

            Path docx = dir.resolve("export.docx");
            var canvas = new com.tonghui.canvas.TeachingCanvas();
            canvas.addRectangle(110, 120, 60, 80);
            canvas.newPage();
            canvas.addText("第二页", 80, 80);
            canvas.save(docx.toFile());
            List<byte[]> docxPages = FileImport.convert(docx.toFile());
            if (docxPages.size() != 2
                    || ImageIO.read(new ByteArrayInputStream(docxPages.get(0))).getWidth() != 1280)
                throw new AssertionError("Exported Word import");

            Path tooMany = dir.resolve("too-many.pdf");
            try (PDDocument document = new PDDocument()) {
                for (int i = 0; i < 41; i++) document.addPage(new PDPage());
                document.save(tooMany.toFile());
            }
            try {
                FileImport.convert(tooMany.toFile());
                throw new AssertionError("page limit");
            } catch (IOException expected) {
                if (!expected.getMessage().contains("40")) throw expected;
            }

            Path unsupported = Files.writeString(dir.resolve("sample.txt"), "text");
            try {
                FileImport.convert(unsupported.toFile());
                throw new AssertionError("unsupported extension");
            } catch (IOException expected) {
                if (!expected.getMessage().contains("PPTX")) throw expected;
            }
            System.out.println("PASS: PNG/PDF/Word import, first-page reuse, exported Word pages, limits");
        } finally {
            try (var files = Files.list(dir)) {
                for (Path path : files.toList()) Files.deleteIfExists(path);
            }
            Files.deleteIfExists(dir);
        }
    }
}
