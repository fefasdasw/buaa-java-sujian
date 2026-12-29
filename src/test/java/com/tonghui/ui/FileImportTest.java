package com.tonghui.ui;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTextBox;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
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

            Path normalDocx = dir.resolve("normal.docx");
            try (XWPFDocument document = new XWPFDocument();
                 FileOutputStream output = new FileOutputStream(normalDocx.toFile())) {
                XWPFParagraph paragraph = document.createParagraph();
                paragraph.createRun().setText("普通 Word 文档导入");
                document.write(output);
            }
            List<byte[]> normalDocxPages = FileImport.convert(normalDocx.toFile());
            if (normalDocxPages.isEmpty()
                    || ImageIO.read(new ByteArrayInputStream(normalDocxPages.get(0))) == null)
                throw new AssertionError("Normal Word import");

            Path normalPptx = dir.resolve("normal.pptx");
            try (XMLSlideShow presentation = new XMLSlideShow();
                 FileOutputStream output = new FileOutputStream(normalPptx.toFile())) {
                presentation.setPageSize(new Dimension(960, 540));
                XSLFSlide slide = presentation.createSlide();
                XSLFTextBox textBox = slide.createTextBox();
                textBox.setAnchor(new Rectangle2D.Double(40, 40, 880, 100));
                textBox.setText("普通 PPTX 幻灯片导入");
                presentation.write(output);
            }
            List<byte[]> normalPptxPages = FileImport.convert(normalPptx.toFile());
            if (normalPptxPages.size() != 1
                    || ImageIO.read(new ByteArrayInputStream(normalPptxPages.get(0))).getWidth() != 1280)
                throw new AssertionError("Normal PowerPoint import");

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
            System.out.println("PASS: PNG/PDF/Word/PPTX import, first-page reuse, limits");
        } finally {
            try (var files = Files.list(dir)) {
                for (Path path : files.toList()) Files.deleteIfExists(path);
            }
            Files.deleteIfExists(dir);
        }
    }
}
