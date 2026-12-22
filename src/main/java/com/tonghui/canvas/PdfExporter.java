package com.tonghui.canvas;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.List;

final class PdfExporter {
    private static final float PAGE_WIDTH = 960f;
    private static final float PAGE_HEIGHT = 540f;

    private PdfExporter() {
    }

    static void write(File target, List<BufferedImage> pages) throws IOException {
        if (pages == null || pages.isEmpty()) {
            throw new IOException("没有可导出的页面");
        }
        try (PDDocument document = new PDDocument()) {
            for (BufferedImage image : pages) {
                PDPage page = new PDPage(new PDRectangle(PAGE_WIDTH, PAGE_HEIGHT));
                document.addPage(page);
                PDImageXObject picture = LosslessFactory.createFromImage(document, image);
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    content.drawImage(picture, 0, 0, PAGE_WIDTH, PAGE_HEIGHT);
                }
            }
            document.save(target);
        }
    }
}
