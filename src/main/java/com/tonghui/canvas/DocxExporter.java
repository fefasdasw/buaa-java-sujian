package com.tonghui.canvas;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

final class DocxExporter {
    private static final long PAGE_WIDTH = 12192000L;
    private static final long PAGE_HEIGHT = 6858000L;
    private static final String XML_HEADER =
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>";

    private DocxExporter() {
    }

    static void write(File target, List<BufferedImage> pages) throws IOException {
        if (pages == null || pages.isEmpty()) {
            throw new IOException("没有可导出的页面");
        }
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(target))) {
            putText(zip, "[Content_Types].xml", contentTypes());
            putText(zip, "_rels/.rels", rootRelationships());
            putText(zip, "word/document.xml", document(pages.size()));
            putText(zip, "word/_rels/document.xml.rels", documentRelationships(pages.size()));
            for (int index = 0; index < pages.size(); index++) {
                putImage(zip, "word/media/image" + (index + 1) + ".png", pages.get(index));
            }
        }
    }

    private static String contentTypes() {
        return XML_HEADER
                + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Default Extension=\"png\" ContentType=\"image/png\"/>"
                + "<Override PartName=\"/word/document.xml\""
                + " ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>"
                + "</Types>";
    }

    private static String rootRelationships() {
        return XML_HEADER
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\""
                + " Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\""
                + " Target=\"word/document.xml\"/>"
                + "</Relationships>";
    }

    private static String document(int pageCount) {
        StringBuilder xml = new StringBuilder(XML_HEADER)
                .append("<w:document")
                .append(" xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"")
                .append(" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"")
                .append(" xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\"")
                .append(" xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\"")
                .append(" xmlns:pic=\"http://schemas.openxmlformats.org/drawingml/2006/picture\">")
                .append("<w:body>");
        for (int number = 1; number <= pageCount; number++) {
            xml.append("<w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"0\"")
                    .append(" w:line=\"20\" w:lineRule=\"exact\"/>")
                    .append("<w:rPr><w:sz w:val=\"2\"/><w:szCs w:val=\"2\"/></w:rPr>")
                    .append("</w:pPr><w:r><w:drawing>").append(anchor(number))
                    .append("</w:drawing></w:r>");
            if (number < pageCount) {
                xml.append("<w:r><w:br w:type=\"page\"/></w:r>");
            }
            xml.append("</w:p>");
        }
        return xml.append("<w:sectPr><w:pgSz w:w=\"19200\" w:h=\"10800\" w:orient=\"landscape\"/>")
                .append("<w:pgMar w:top=\"0\" w:right=\"0\" w:bottom=\"0\" w:left=\"0\"")
                .append(" w:header=\"0\" w:footer=\"0\" w:gutter=\"0\"/>")
                .append("</w:sectPr></w:body></w:document>").toString();
    }

    private static String anchor(int number) {
        return "<wp:anchor distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\" simplePos=\"0\""
                + " relativeHeight=\"0\" behindDoc=\"1\" locked=\"0\" layoutInCell=\"1\" allowOverlap=\"1\">"
                + "<wp:simplePos x=\"0\" y=\"0\"/>"
                + "<wp:positionH relativeFrom=\"page\"><wp:posOffset>0</wp:posOffset></wp:positionH>"
                + "<wp:positionV relativeFrom=\"page\"><wp:posOffset>0</wp:posOffset></wp:positionV>"
                + "<wp:extent cx=\"" + PAGE_WIDTH + "\" cy=\"" + PAGE_HEIGHT + "\"/>"
                + "<wp:effectExtent l=\"0\" t=\"0\" r=\"0\" b=\"0\"/><wp:wrapNone/>"
                + "<wp:docPr id=\"" + number + "\" name=\"Page " + number + "\"/>"
                + "<wp:cNvGraphicFramePr><a:graphicFrameLocks noChangeAspect=\"1\"/>"
                + "</wp:cNvGraphicFramePr><a:graphic><a:graphicData"
                + " uri=\"http://schemas.openxmlformats.org/drawingml/2006/picture\"><pic:pic>"
                + "<pic:nvPicPr><pic:cNvPr id=\"0\" name=\"image" + number + ".png\"/>"
                + "<pic:cNvPicPr/></pic:nvPicPr><pic:blipFill><a:blip r:embed=\"rId" + number + "\"/>"
                + "<a:stretch><a:fillRect/></a:stretch></pic:blipFill><pic:spPr><a:xfrm>"
                + "<a:off x=\"0\" y=\"0\"/><a:ext cx=\"" + PAGE_WIDTH + "\" cy=\"" + PAGE_HEIGHT + "\"/>"
                + "</a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></pic:spPr>"
                + "</pic:pic></a:graphicData></a:graphic></wp:anchor>";
    }

    private static String documentRelationships(int pageCount) {
        StringBuilder xml = new StringBuilder(XML_HEADER)
                .append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">");
        for (int number = 1; number <= pageCount; number++) {
            xml.append("<Relationship Id=\"rId").append(number).append("\"")
                    .append(" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\"")
                    .append(" Target=\"media/image").append(number).append(".png\"/>");
        }
        return xml.append("</Relationships>").toString();
    }

    private static void putText(ZipOutputStream zip, String name, String content)
            throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static void putImage(ZipOutputStream zip, String name, BufferedImage image)
            throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        if (!ImageIO.write(image, "png", bytes)) {
            throw new IOException("PNG 编码失败");
        }
        zip.putNextEntry(new ZipEntry(name));
        zip.write(bytes.toByteArray());
        zip.closeEntry();
    }
}
