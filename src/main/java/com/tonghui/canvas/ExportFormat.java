package com.tonghui.canvas;

import javax.swing.JFileChooser;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.io.File;
import java.util.Locale;

public enum ExportFormat {
    PPTX("pptx", "PowerPoint 演示文稿 (*.pptx)"),
    PDF("pdf", "PDF 文档 (*.pdf)"),
    DOCX("docx", "Word 文档 (*.docx)"),
    PNG("png", "PNG 图片（当前页） (*.png)");

    private final String extension;
    private final String description;

    ExportFormat(String extension, String description) {
        this.extension = extension;
        this.description = description;
    }

    public String extension() {
        return extension;
    }

    public FileNameExtensionFilter filter() {
        return new FileNameExtensionFilter(description, extension);
    }

    public static void installFilters(JFileChooser chooser, ExportFormat preferred) {
        for (ExportFormat format : values()) {
            chooser.addChoosableFileFilter(format.filter());
        }
        chooser.setFileFilter(preferred.filter());
    }

    public static ExportFormat selected(JFileChooser chooser, ExportFormat fallback) {
        if (chooser.getFileFilter() instanceof FileNameExtensionFilter filter
                && filter.getExtensions().length > 0) {
            for (ExportFormat format : values()) {
                if (format.extension.equalsIgnoreCase(filter.getExtensions()[0])) {
                    return format;
                }
            }
        }
        return fallback;
    }

    public static ExportFormat from(File file) {
        String name = file.getName().toLowerCase(Locale.ROOT);
        for (ExportFormat format : values()) {
            if (name.endsWith("." + format.extension)) {
                return format;
            }
        }
        throw new IllegalArgumentException("仅支持导出 PPTX、PDF、Word（.docx）和 PNG");
    }

    public File ensureExtension(File file) {
        String name = file.getName().toLowerCase(Locale.ROOT);
        for (ExportFormat format : values()) {
            if (name.endsWith("." + format.extension)) {
                return file;
            }
        }
        return new File(file.getParentFile(), file.getName() + "." + extension);
    }
}
