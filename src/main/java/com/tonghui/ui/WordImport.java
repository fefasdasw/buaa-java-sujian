package com.tonghui.ui;

import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.hwpf.extractor.WordExtractor;
import org.apache.poi.hwpf.usermodel.Picture;
import org.apache.poi.xwpf.usermodel.IBodyElement;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.UnderlinePatterns;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFPicture;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

final class WordImport {
    private static final int MAX_PAGES = 40;
    private static final int PAGE_WIDTH = 1280;
    private static final int PAGE_HEIGHT = 1810;
    private static final int MARGIN = 72;
    private static final float PIXELS_PER_POINT = 2.15f;

    private WordImport() {
    }

    static List<byte[]> convert(File file) throws IOException {
        if (file == null || !file.isFile()) {
            throw new IOException("请选择存在的 Word 文件");
        }
        String name = file.getName().toLowerCase(Locale.ROOT);
        if (name.endsWith(".docx")) {
            List<byte[]> exported = exportedDocxPages(file);
            if (exported != null) return exported;
            try (InputStream input = Files.newInputStream(file.toPath());
                 XWPFDocument document = new XWPFDocument(input)) {
                Renderer renderer = new Renderer();
                renderer.render(document);
                return renderer.finish();
            }
        }
        if (name.endsWith(".doc")) {
            try (InputStream input = Files.newInputStream(file.toPath());
                 HWPFDocument document = new HWPFDocument(input);
                 WordExtractor extractor = new WordExtractor(document)) {
                Renderer renderer = new Renderer();
                renderer.renderLegacy(extractor.getParagraphText(),
                        document.getPicturesTable().getAllPictures());
                return renderer.finish();
            }
        }
        throw new IOException("请选择 Word 文件（.doc 或 .docx）");
    }

    private static List<byte[]> exportedDocxPages(File file) throws IOException {
        try (ZipFile zip = new ZipFile(file)) {
            ZipEntry documentEntry = zip.getEntry("word/document.xml");
            if (documentEntry == null) return null;
            String xml;
            try (InputStream input = zip.getInputStream(documentEntry)) {
                xml = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            }
            int pageCount = xml.split("<wp:anchor ", -1).length - 1;
            if (pageCount == 0 || xml.contains("<w:t>") || xml.contains("<w:t ")) return null;
            for (int number = 1; number <= pageCount; number++) {
                if (!xml.contains("name=\"Page " + number + "\"")) return null;
            }
            if (pageCount > MAX_PAGES) throw new IOException("每次最多导入 40 页");
            List<byte[]> pages = new ArrayList<>(pageCount);
            for (int number = 1; number <= pageCount; number++) {
                ZipEntry entry = zip.getEntry("word/media/image" + number + ".png");
                if (entry == null) return null;
                byte[] bytes;
                try (InputStream input = zip.getInputStream(entry)) {
                    bytes = input.readAllBytes();
                }
                if (ImageIO.read(new ByteArrayInputStream(bytes)) == null) return null;
                pages.add(bytes);
            }
            return pages;
        }
    }

    private static final class Renderer {
        private final List<BufferedImage> pages = new ArrayList<>();
        private BufferedImage current;
        private Graphics2D graphics;
        private int y;
        private boolean hasContent;

        private Renderer() throws IOException {
            newPage();
        }

        private void render(XWPFDocument document) throws IOException {
            for (IBodyElement element : document.getBodyElements()) {
                if (element instanceof XWPFParagraph paragraph) {
                    drawParagraph(paragraph);
                } else if (element instanceof XWPFTable table) {
                    drawTable(table);
                }
            }
        }

        private void renderLegacy(String[] paragraphs, List<Picture> pictures)
                throws IOException {
            for (String paragraph : paragraphs) {
                String text = paragraph == null ? ""
                        : paragraph.replace("\r", "").replace("\n", "");
                drawPlainText(text, defaultStyle());
            }
            for (Picture picture : pictures) {
                drawImage(picture.getContent(), contentWidth());
            }
        }

        private void drawParagraph(XWPFParagraph paragraph) throws IOException {
            String paragraphText = paragraph.getText();
            List<XWPFPicture> pictures = new ArrayList<>();
            for (XWPFRun run : paragraph.getRuns()) {
                pictures.addAll(run.getEmbeddedPictures());
            }
            if ((paragraphText == null || paragraphText.isEmpty()) && pictures.isEmpty()
                    && !paragraph.isPageBreak()) {
                ensureSpace((int) (12 * PIXELS_PER_POINT));
                y += (int) (10 * PIXELS_PER_POINT);
                return;
            }

            double indent = Math.max(0, paragraph.getIndentationLeft() / 1440.0 * PAGE_WIDTH);
            indent = Math.min(indent, contentWidth() - 160);
            double x = MARGIN + indent;
            double available = contentWidth() - indent;
            ParagraphAlignment alignment = paragraph.getAlignment();
            addSpace(paragraph.getSpacingBefore());

            Line line = new Line();
            for (XWPFRun run : paragraph.getRuns()) {
                String text = run.text();
                if (text == null || text.isEmpty()) continue;
                line = appendRun(line, text, style(run), alignment, x, available);
            }
            if (!line.parts.isEmpty()) {
                flushLine(line, alignment, x, available);
            } else if (pictures.isEmpty()) {
                y += (int) (12 * PIXELS_PER_POINT);
            }

            for (XWPFPicture picture : pictures) {
                drawImage(picture.getPictureData().getData(),
                        picture.getWidth() * PIXELS_PER_POINT);
            }
            addSpace(paragraph.getSpacingAfter());
            if (paragraph.isPageBreak() && hasContent && y > MARGIN + 2) {
                newPage();
            }
        }

        private void drawTable(XWPFTable table) throws IOException {
            for (XWPFTableRow row : table.getRows()) {
                StringBuilder text = new StringBuilder();
                for (XWPFTableCell cell : row.getTableCells()) {
                    if (!text.isEmpty()) text.append("    │    ");
                    String value = cell.getTextRecursively();
                    text.append(value == null ? "" : value.replaceAll("[\\r\\n]+", " ").trim());
                }
                ensureSpace(30);
                drawPlainText(text.toString(), defaultStyle());
                graphics.setColor(new Color(0xCBD5E1));
                graphics.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y);
                y += 8;
            }
            y += 8;
        }

        private void drawPlainText(String text, TextStyle style) throws IOException {
            if (text == null || text.isEmpty()) {
                y += (int) (12 * PIXELS_PER_POINT);
                return;
            }
            Line line = appendRun(new Line(), text, style, ParagraphAlignment.LEFT,
                    MARGIN, contentWidth());
            if (!line.parts.isEmpty()) {
                flushLine(line, ParagraphAlignment.LEFT, MARGIN, contentWidth());
            }
            addSpace(120);
        }

        private Line appendRun(Line line, String text, TextStyle style,
                               ParagraphAlignment alignment, double x, double available)
                throws IOException {
            for (int offset = 0; offset < text.length(); ) {
                int codePoint = text.codePointAt(offset);
                offset += Character.charCount(codePoint);
                if (codePoint == '\r') continue;
                if (codePoint == '\n') {
                    if (!line.parts.isEmpty()) {
                        flushLine(line, alignment, x, available);
                    } else {
                        y += lineHeight(style);
                    }
                    line = new Line();
                    continue;
                }
                String token = codePoint == '\t'
                        ? "    " : new String(Character.toChars(codePoint));
                FontMetrics metrics = graphics.getFontMetrics(style.font);
                double width = metrics.stringWidth(token);
                if (!line.parts.isEmpty() && line.width + width > available) {
                    flushLine(line, alignment, x, available);
                    line = new Line();
                }
                line.append(token, width, style, lineHeight(style));
            }
            return line;
        }

        private void flushLine(Line line, ParagraphAlignment alignment,
                               double x, double available) throws IOException {
            if (line.parts.isEmpty()) return;
            ensureSpace(line.height);
            double drawX = x;
            if (alignment == ParagraphAlignment.CENTER) {
                drawX += Math.max(0, (available - line.width) / 2);
            } else if (alignment == ParagraphAlignment.RIGHT) {
                drawX += Math.max(0, available - line.width);
            }
            for (Part part : line.parts) {
                graphics.setFont(part.style.font);
                graphics.setColor(part.style.color);
                graphics.drawString(part.text, (float) drawX, (float) (y
                        + graphics.getFontMetrics(part.style.font).getAscent()));
                if (part.style.underline || part.style.strike) {
                    int thickness = Math.max(1, Math.round(part.style.font.getSize2D() / 16));
                    int lineY = y + graphics.getFontMetrics(part.style.font).getAscent() + 3;
                    if (part.style.underline) {
                        graphics.fillRect((int) drawX, lineY, (int) Math.ceil(part.width), thickness);
                    }
                    if (part.style.strike) {
                        graphics.fillRect((int) drawX,
                                y + line.height / 2, (int) Math.ceil(part.width), thickness);
                    }
                }
                drawX += part.width;
            }
            y += line.height;
            hasContent = true;
        }

        private void drawImage(byte[] data, double requestedWidth) throws IOException {
            if (data == null || data.length == 0) return;
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(data));
            if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) return;
            double width = requestedWidth;
            if (!Double.isFinite(width) || width <= 0) width = contentWidth();
            width = Math.min(contentWidth(), Math.max(120, width));
            double height = width * image.getHeight() / image.getWidth();
            double maxHeight = PAGE_HEIGHT - MARGIN * 2;
            if (height > maxHeight) {
                width *= maxHeight / height;
                height = maxHeight;
            }
            ensureSpace((int) Math.ceil(height));
            int drawX = MARGIN + (int) Math.max(0, (contentWidth() - width) / 2);
            int drawY = y;
            graphics.drawImage(image, drawX, drawY, (int) Math.round(width),
                    (int) Math.round(height), null);
            y += (int) Math.ceil(height) + 12;
            hasContent = true;
        }

        private void addSpace(double twips) {
            double pixels = Math.max(0, twips / 20.0 * PIXELS_PER_POINT);
            y += (int) Math.min(96, pixels);
        }

        private int lineHeight(TextStyle style) {
            FontMetrics metrics = graphics.getFontMetrics(style.font);
            return Math.max(1, metrics.getHeight() + 4);
        }

        private TextStyle style(XWPFRun run) {
            double pointSize = run.getFontSizeAsDouble() == null
                    ? 10.5 : run.getFontSizeAsDouble();
            int fontStyle = (run.isBold() ? Font.BOLD : Font.PLAIN)
                    | (run.isItalic() ? Font.ITALIC : Font.PLAIN);
            String family = run.getFontFamily();
            if (family == null || family.isBlank()) family = "Microsoft YaHei";
            Font font = new Font(family, fontStyle,
                    Math.max(1, Math.round((float) pointSize * PIXELS_PER_POINT)));
            if (!font.canDisplay('中')) {
                font = new Font(Font.DIALOG, fontStyle, font.getSize());
            }
            Color color = parseColor(run.getColor(), Color.BLACK);
            return new TextStyle(font, color,
                    run.getUnderline() != UnderlinePatterns.NONE,
                    run.isStrikeThrough());
        }

        private TextStyle defaultStyle() {
            Font font = new Font("Microsoft YaHei", Font.PLAIN,
                    Math.round(10.5f * PIXELS_PER_POINT));
            if (!font.canDisplay('中')) {
                font = new Font(Font.DIALOG, Font.PLAIN, font.getSize());
            }
            return new TextStyle(font, Color.BLACK, false, false);
        }

        private void ensureSpace(int height) throws IOException {
            if (y + height > PAGE_HEIGHT - MARGIN && y > MARGIN + 2) {
                newPage();
            }
        }

        private void newPage() throws IOException {
            if (current != null) {
                graphics.dispose();
                pages.add(current);
            }
            if (pages.size() >= MAX_PAGES) {
                throw new IOException("每次最多导入 40 页");
            }
            current = new BufferedImage(PAGE_WIDTH, PAGE_HEIGHT, BufferedImage.TYPE_INT_RGB);
            graphics = current.createGraphics();
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, PAGE_WIDTH, PAGE_HEIGHT);
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING,
                    RenderingHints.VALUE_RENDER_QUALITY);
            y = MARGIN;
            hasContent = false;
        }

        private List<byte[]> finish() throws IOException {
            if (current != null) {
                graphics.dispose();
                pages.add(current);
                current = null;
            }
            List<byte[]> result = new ArrayList<>(pages.size());
            for (BufferedImage page : pages) {
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                if (!ImageIO.write(page, "png", output)) {
                    throw new IOException("Word 页面渲染失败");
                }
                result.add(output.toByteArray());
            }
            return result;
        }

        private int contentWidth() {
            return PAGE_WIDTH - MARGIN * 2;
        }
    }

    private static Color parseColor(String value, Color fallback) {
        if (value == null || value.isBlank()) return fallback;
        try {
            return Color.decode(value.startsWith("#") ? value : "#" + value);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private record TextStyle(Font font, Color color, boolean underline, boolean strike) {
    }

    private static final class Line {
        private final List<Part> parts = new ArrayList<>();
        private double width;
        private int height;

        private void append(String text, double partWidth, TextStyle style, int partHeight) {
            if (!parts.isEmpty()) {
                Part previous = parts.get(parts.size() - 1);
                if (previous.style == style) {
                    previous.text += text;
                    previous.width += partWidth;
                    width += partWidth;
                    height = Math.max(height, partHeight);
                    return;
                }
            }
            parts.add(new Part(text, partWidth, style));
            width += partWidth;
            height = Math.max(height, partHeight);
        }
    }

    private static final class Part {
        private String text;
        private double width;
        private final TextStyle style;

        private Part(String text, double width, TextStyle style) {
            this.text = text;
            this.width = width;
            this.style = style;
        }
    }
}
