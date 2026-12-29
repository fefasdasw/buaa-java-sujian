package com.tonghui.ui;

import org.apache.poi.sl.usermodel.PaintStyle;
import org.apache.poi.sl.usermodel.ShapeType;
import org.apache.poi.sl.usermodel.TextParagraph;
import org.apache.poi.sl.usermodel.VerticalAlignment;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFBackground;
import org.apache.poi.xslf.usermodel.XSLFGroupShape;
import org.apache.poi.xslf.usermodel.XSLFPictureShape;
import org.apache.poi.xslf.usermodel.XSLFShape;
import org.apache.poi.xslf.usermodel.XSLFSimpleShape;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTextParagraph;
import org.apache.poi.xslf.usermodel.XSLFTextRun;
import org.apache.poi.xslf.usermodel.XSLFTextShape;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class SlideImport {
    private static final int MAX_PAGES = 40;
    private static final int OUTPUT_WIDTH = 1280;

    private SlideImport() {
    }

    static List<byte[]> convert(File file) throws IOException, InterruptedException {
        if (file == null || !file.isFile()
                || !file.getName().toLowerCase(Locale.ROOT).endsWith(".pptx")) {
            throw new IOException("请选择 .pptx 文件");
        }
        try (InputStream input = Files.newInputStream(file.toPath());
             XMLSlideShow presentation = new XMLSlideShow(input)) {
            List<XSLFSlide> slides = presentation.getSlides();
            if (slides.isEmpty()) throw new IOException("未能读取幻灯片");
            if (slides.size() > MAX_PAGES) throw new IOException("每次最多导入 40 页");
            Dimension pageSize = presentation.getPageSize();
            if (pageSize == null || pageSize.getWidth() <= 0 || pageSize.getHeight() <= 0) {
                throw new IOException("幻灯片页面尺寸无效");
            }
            double scale = OUTPUT_WIDTH / pageSize.getWidth();
            int outputHeight = Math.max(1, (int) Math.round(pageSize.getHeight() * scale));
            List<byte[]> pages = new ArrayList<>(slides.size());
            for (XSLFSlide slide : slides) {
                pages.add(renderSlide(slide, outputHeight, scale));
            }
            return pages;
        }
    }

    private static byte[] renderSlide(XSLFSlide slide, int height, double scale)
            throws IOException {
        BufferedImage image = new BufferedImage(OUTPUT_WIDTH, height,
                BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING,
                    RenderingHints.VALUE_RENDER_QUALITY);
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, OUTPUT_WIDTH, height);
            XSLFBackground background = slide.getBackground();
            Color backgroundFill = background == null ? null : background.getFillColor();
            if (backgroundFill != null && backgroundFill.getAlpha() > 0) {
                graphics.setColor(backgroundFill);
                graphics.fillRect(0, 0, OUTPUT_WIDTH, height);
            }
            drawShapes(graphics, slide.getShapes(), new AffineTransform(), scale);
        } finally {
            graphics.dispose();
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        if (!ImageIO.write(image, "png", output)) {
            throw new IOException("PPTX 页面渲染失败");
        }
        return output.toByteArray();
    }

    private static void drawShapes(Graphics2D graphics, List<XSLFShape> shapes,
                                   AffineTransform pointTransform, double baseScale) {
        for (XSLFShape shape : shapes) {
            if (shape instanceof XSLFGroupShape group) {
                Rectangle2D anchor = group.getAnchor();
                Rectangle2D interior = group.getInteriorAnchor();
                if (anchor == null || interior == null
                        || interior.getWidth() <= 0 || interior.getHeight() <= 0) {
                    drawShapes(graphics, group.getShapes(), pointTransform, baseScale);
                    continue;
                }
                AffineTransform childTransform = new AffineTransform(pointTransform);
                childTransform.translate(anchor.getX(), anchor.getY());
                childTransform.scale(anchor.getWidth() / interior.getWidth(),
                        anchor.getHeight() / interior.getHeight());
                childTransform.translate(-interior.getX(), -interior.getY());
                drawShapes(graphics, group.getShapes(), childTransform, baseScale);
                continue;
            }
            drawShape(graphics, shape, pointTransform, baseScale);
        }
    }

    private static void drawShape(Graphics2D graphics, XSLFShape shape,
                                  AffineTransform pointTransform, double baseScale) {
        Rectangle2D sourceAnchor = shape.getAnchor();
        if (sourceAnchor == null) return;
        AffineTransform toPixels = AffineTransform.getScaleInstance(baseScale, baseScale);
        toPixels.concatenate(pointTransform);
        Rectangle2D anchor = toPixels.createTransformedShape(sourceAnchor).getBounds2D();
        if (anchor.getWidth() <= 0 || anchor.getHeight() <= 0) return;
        double localScale = Math.max(0.01, Math.hypot(toPixels.getScaleX(),
                toPixels.getShearY()));

        if (shape instanceof XSLFPictureShape picture) {
            drawPicture(graphics, picture, anchor);
            return;
        }
        if (shape instanceof XSLFSimpleShape simple) {
            drawFillAndLine(graphics, simple, anchor, localScale);
        }
        if (shape instanceof XSLFTextShape textShape) {
            drawText(graphics, textShape, anchor, localScale);
        }
    }

    private static void drawPicture(Graphics2D graphics, XSLFPictureShape picture,
                                    Rectangle2D anchor) {
        if (picture.getPictureData() == null) return;
        byte[] data = picture.getPictureData().getData();
        if (data == null || data.length == 0) return;
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(data));
            if (image == null) return;
            graphics.drawImage(image, (int) Math.round(anchor.getX()),
                    (int) Math.round(anchor.getY()),
                    Math.max(1, (int) Math.round(anchor.getWidth())),
                    Math.max(1, (int) Math.round(anchor.getHeight())), null);
        } catch (IOException ignored) {
            // Unsupported picture formats are skipped without aborting the slide.
        }
    }

    private static void drawFillAndLine(Graphics2D graphics, XSLFSimpleShape shape,
                                        Rectangle2D anchor, double scale) {
        ShapeType type = shape.getShapeType();
        Shape outline = shapeFor(type, anchor);
        Color fill = shape.getFillColor();
        if (fill != null && fill.getAlpha() > 0 && type != ShapeType.LINE
                && type != ShapeType.LINE_INV) {
            graphics.setColor(fill);
            graphics.fill(outline);
        }
        Color line = shape.getLineColor();
        double width = shape.getLineWidth();
        if (line != null && line.getAlpha() > 0 && width > 0) {
            graphics.setColor(line);
            graphics.setStroke(new BasicStroke(
                    Math.max(1f, (float) (width * scale)),
                    BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            graphics.draw(outline);
        }
    }

    private static Shape shapeFor(ShapeType type, Rectangle2D anchor) {
        if (type == ShapeType.LINE || type == ShapeType.LINE_INV) {
            return new Line2D.Double(anchor.getX(), anchor.getY(),
                    anchor.getMaxX(), anchor.getMaxY());
        }
        if (type == ShapeType.ELLIPSE) {
            return new Ellipse2D.Double(anchor.getX(), anchor.getY(),
                    anchor.getWidth(), anchor.getHeight());
        }
        if (type == ShapeType.ROUND_RECT || type == ShapeType.ROUND_1_RECT
                || type == ShapeType.ROUND_2_SAME_RECT
                || type == ShapeType.ROUND_2_DIAG_RECT
                || type == ShapeType.SNIP_ROUND_RECT
                || type == ShapeType.SNIP_1_RECT
                || type == ShapeType.SNIP_2_SAME_RECT
                || type == ShapeType.SNIP_2_DIAG_RECT) {
            double radius = Math.min(anchor.getWidth(), anchor.getHeight()) * 0.16;
            return new RoundRectangle2D.Double(anchor.getX(), anchor.getY(),
                    anchor.getWidth(), anchor.getHeight(), radius, radius);
        }
        return new Rectangle2D.Double(anchor.getX(), anchor.getY(),
                anchor.getWidth(), anchor.getHeight());
    }

    private static void drawText(Graphics2D graphics, XSLFTextShape shape,
                                 Rectangle2D anchor, double scale) {
        double left = anchor.getX() + shape.getLeftInset() * scale;
        double top = anchor.getY() + shape.getTopInset() * scale;
        double width = Math.max(1, anchor.getWidth()
                - (shape.getLeftInset() + shape.getRightInset()) * scale);
        double height = Math.max(1, anchor.getHeight()
                - (shape.getTopInset() + shape.getBottomInset()) * scale);
        List<Line> lines = new ArrayList<>();
        TextStyle fallback = defaultStyle(scale);

        for (XSLFTextParagraph paragraph : shape.getTextParagraphs()) {
            TextParagraph.TextAlign alignment = paragraph.getTextAlign() == null
                    ? TextParagraph.TextAlign.LEFT : paragraph.getTextAlign();
            int before = lines.size();
            Line current = new Line(alignment);
            if (paragraph.isBullet()) {
                String bullet = paragraph.getBulletCharacter();
                if (bullet == null || bullet.isBlank()) bullet = "•";
                TextStyle bulletStyle = fallback;
                if (!paragraph.getTextRuns().isEmpty()) {
                    bulletStyle = style(paragraph.getTextRuns().get(0), scale);
                }
                current = appendRun(graphics, current, lines, bullet + " ",
                        bulletStyle, width);
            }
            for (XSLFTextRun run : paragraph.getTextRuns()) {
                String text = run.getRawText();
                if (text == null || text.isEmpty()) continue;
                current = appendRun(graphics, current, lines, text,
                        style(run, scale), width);
            }
            if (!current.parts.isEmpty()) {
                lines.add(current);
            } else if (lines.size() == before) {
                Line blank = new Line(alignment);
                blank.height = fallback.height(graphics);
                lines.add(blank);
            }
            if (paragraph.getSpaceAfter() != null && lines.size() > before) {
                double spacing = Math.max(0, paragraph.getSpaceAfter() * scale);
                lines.get(lines.size() - 1).spaceAfter = spacing;
            }
        }
        if (lines.isEmpty()) return;

        double totalHeight = 0;
        for (Line line : lines) {
            totalHeight += line.height + line.spaceAfter;
        }
        double drawY = top;
        VerticalAlignment vertical = shape.getVerticalAlignment();
        if (vertical == VerticalAlignment.MIDDLE) {
            drawY += Math.max(0, (height - totalHeight) / 2);
        } else if (vertical == VerticalAlignment.BOTTOM) {
            drawY += Math.max(0, height - totalHeight);
        }

        Shape oldClip = graphics.getClip();
        graphics.clip(anchor);
        for (Line line : lines) {
            double drawX = left;
            if (line.alignment == TextParagraph.TextAlign.CENTER) {
                drawX += Math.max(0, (width - line.width) / 2);
            } else if (line.alignment == TextParagraph.TextAlign.RIGHT) {
                drawX += Math.max(0, width - line.width);
            }
            for (Part part : line.parts) {
                graphics.setFont(part.style.font);
                graphics.setColor(part.style.color);
                graphics.drawString(part.text, (float) drawX, (float) (drawY
                        + graphics.getFontMetrics(part.style.font).getAscent()));
                if (part.style.underline || part.style.strike) {
                    int thickness = Math.max(1, Math.round(part.style.font.getSize2D() / 16));
                    int lineY = (int) drawY
                            + graphics.getFontMetrics(part.style.font).getAscent() + 3;
                    if (part.style.underline) {
                        graphics.fillRect((int) drawX, lineY,
                                (int) Math.ceil(part.width), thickness);
                    }
                    if (part.style.strike) {
                        graphics.fillRect((int) drawX, (int) (drawY + line.height / 2),
                                (int) Math.ceil(part.width), thickness);
                    }
                }
                drawX += part.width;
            }
            drawY += line.height + line.spaceAfter;
        }
        graphics.setClip(oldClip);
    }

    private static Line appendRun(Graphics2D graphics, Line line, List<Line> completed,
                                  String text, TextStyle style, double available) {
        for (int offset = 0; offset < text.length(); ) {
            int codePoint = text.codePointAt(offset);
            offset += Character.charCount(codePoint);
            if (codePoint == '\r') continue;
            if (codePoint == '\n') {
                if (!line.parts.isEmpty()) {
                    completed.add(line);
                }
                line = new Line(line.alignment);
                continue;
            }
            String token = codePoint == '\t'
                    ? "    " : new String(Character.toChars(codePoint));
            FontMetrics metrics = graphics.getFontMetrics(style.font);
            double tokenWidth = metrics.stringWidth(token);
            if (!line.parts.isEmpty() && line.width + tokenWidth > available) {
                completed.add(line);
                line = new Line(line.alignment);
            }
            line.append(token, tokenWidth, style, style.height(graphics));
        }
        return line;
    }

    private static TextStyle style(XSLFTextRun run, double scale) {
        double pointSize = run.getFontSize() == null ? 18.0 : run.getFontSize();
        int fontStyle = (run.isBold() ? Font.BOLD : Font.PLAIN)
                | (run.isItalic() ? Font.ITALIC : Font.PLAIN);
        String family = run.getFontFamily();
        if (family == null || family.isBlank()) family = "Microsoft YaHei";
        Font font = new Font(family, fontStyle,
                Math.max(1, (int) Math.round(pointSize * scale)));
        if (!font.canDisplay('中')) {
            font = new Font(Font.DIALOG, fontStyle, font.getSize());
        }
        Color color = paintColor(run.getFontColor(), Color.BLACK);
        return new TextStyle(font, color, run.isUnderlined(), run.isStrikethrough());
    }

    private static TextStyle defaultStyle(double scale) {
        Font font = new Font("Microsoft YaHei", Font.PLAIN,
                Math.max(1, (int) Math.round(18 * scale)));
        if (!font.canDisplay('中')) {
            font = new Font(Font.DIALOG, Font.PLAIN, font.getSize());
        }
        return new TextStyle(font, Color.BLACK, false, false);
    }

    private static Color paintColor(PaintStyle paint, Color fallback) {
        if (paint instanceof PaintStyle.SolidPaint solid
                && solid.getSolidColor() != null
                && solid.getSolidColor().getColor() != null) {
            return solid.getSolidColor().getColor();
        }
        return fallback;
    }

    private record TextStyle(Font font, Color color, boolean underline, boolean strike) {
        private int height(Graphics2D graphics) {
            return Math.max(1, graphics.getFontMetrics(font).getHeight() + 3);
        }
    }

    private static final class Line {
        private final TextParagraph.TextAlign alignment;
        private final List<Part> parts = new ArrayList<>();
        private double width;
        private int height;
        private double spaceAfter;

        private Line(TextParagraph.TextAlign alignment) {
            this.alignment = alignment;
        }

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
