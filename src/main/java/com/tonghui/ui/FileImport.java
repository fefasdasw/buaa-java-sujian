package com.tonghui.ui;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

import javax.imageio.ImageIO;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

final class FileImport {
    private static final int MAX_PAGES = 40;

    private FileImport() {}

    static FileNameExtensionFilter filter() {
        return new FileNameExtensionFilter(
                "PDF / Word / PNG / PPTX", "pdf", "doc", "docx", "png", "pptx");
    }

    static List<byte[]> convert(File file) throws IOException, InterruptedException {
        if (file == null || !file.isFile()) throw new IOException("请选择存在的文件");
        String name = file.getName().toLowerCase(Locale.ROOT);
        if (name.endsWith(".pptx")) return SlideImport.convert(file);
        if (name.endsWith(".png")) return List.of(readPng(file));
        if (name.endsWith(".pdf")) return renderPdf(file);
        if (name.endsWith(".doc") || name.endsWith(".docx")) return WordImport.convert(file);
        throw new IOException("仅支持 PDF、Word（.doc/.docx）、PNG 和 PPTX 文件");
    }

    private static byte[] readPng(File file) throws IOException {
        byte[] bytes = Files.readAllBytes(file.toPath());
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
        if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0)
            throw new IOException("PNG 图片无法读取");
        return bytes;
    }

    private static List<byte[]> renderPdf(File file) throws IOException {
        int count;
        try (PDDocument document = PDDocument.load(file)) {
            count = document.getNumberOfPages();
            if (count == 0) throw new IOException("文件中没有可导入的页面");
            if (count > MAX_PAGES) throw new IOException("每次最多导入 40 页");
        } catch (InvalidPasswordException e) {
            throw new IOException("PDF 受密码保护，无法导入", e);
        }
        int workers = Math.min(2, Math.min(count, Runtime.getRuntime().availableProcessors()));
        if (workers <= 1) return renderPdfRange(file, count, 0, 1);
        var executor = Executors.newFixedThreadPool(workers);
        try {
            byte[][] pages = new byte[count][];
            List<Future<?>> futures = new ArrayList<>(workers);
            for (int worker = 0; worker < workers; worker++) {
                int start = worker;
                futures.add(executor.submit(() -> {
                    List<byte[]> rendered = renderPdfRange(file, count, start, workers);
                    for (int index = start, offset = 0; index < count; index += workers, offset++) {
                        pages[index] = rendered.get(offset);
                    }
                    return null;
                }));
            }
            for (Future<?> future : futures) {
                try {
                    future.get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IOException("PDF 转换已取消", e);
                } catch (ExecutionException e) {
                    Throwable cause = e.getCause();
                    if (cause instanceof IOException io) throw io;
                    if (cause instanceof RuntimeException runtime) throw runtime;
                    throw new IOException("PDF 转换失败", cause);
                }
            }
            return Arrays.asList(pages);
        } finally {
            executor.shutdownNow();
        }
    }

    private static List<byte[]> renderPdfRange(
            File file, int count, int start, int step) throws IOException {
        try (PDDocument document = PDDocument.load(file)) {
            PDFRenderer renderer = new PDFRenderer(document);
            List<byte[]> pages = new ArrayList<>((count - start + step - 1) / step);
            for (int index = start; index < count; index += step) {
                PDPage page = document.getPage(index);
                PDRectangle box = page.getCropBox();
                float scale = Math.min(2.0f, 1280.0f / Math.max(box.getWidth(), box.getHeight()));
                BufferedImage image = renderer.renderImage(index, scale, ImageType.RGB);
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                if (!ImageIO.write(image, "png", output))
                    throw new IOException("第 " + (index + 1) + " 页渲染失败");
                pages.add(output.toByteArray());
            }
            return pages;
        } catch (InvalidPasswordException e) {
            throw new IOException("PDF 受密码保护，无法导入", e);
        }
    }

}
