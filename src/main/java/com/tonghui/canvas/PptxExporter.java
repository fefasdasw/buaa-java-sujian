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

final class PptxExporter {
    private static final long SLIDE_WIDTH = 12192000L;
    private static final long SLIDE_HEIGHT = 6858000L;
    private static final String XML_HEADER =
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>";
    private static final String NAMESPACES =
            " xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\""
                    + " xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\""
                    + " xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\"";

    private PptxExporter() {
    }

    static void write(File target, List<BufferedImage> pages) throws IOException {
        if (pages == null || pages.isEmpty()) {
            throw new IOException("没有可导出的页面");
        }
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(target))) {
            putText(zip, "[Content_Types].xml", contentTypes(pages.size()));
            putText(zip, "_rels/.rels", rootRelationships());
            putText(zip, "docProps/core.xml", coreProperties());
            putText(zip, "docProps/app.xml", appProperties(pages.size()));
            putText(zip, "ppt/presentation.xml", presentation(pages.size()));
            putText(zip, "ppt/_rels/presentation.xml.rels", presentationRelationships(pages.size()));
            putText(zip, "ppt/presProps.xml", presentationProperties());
            putText(zip, "ppt/_rels/presProps.xml.rels", emptyRelationships());
            putText(zip, "ppt/viewProps.xml", viewProperties());
            putText(zip, "ppt/_rels/viewProps.xml.rels", emptyRelationships());
            putText(zip, "ppt/theme/theme1.xml", theme());
            putText(zip, "ppt/slideMasters/slideMaster1.xml", slideMaster());
            putText(zip, "ppt/slideMasters/_rels/slideMaster1.xml.rels",
                    slideMasterRelationships());
            putText(zip, "ppt/slideLayouts/slideLayout1.xml", slideLayout());
            putText(zip, "ppt/slideLayouts/_rels/slideLayout1.xml.rels",
                    slideLayoutRelationships());
            for (int index = 0; index < pages.size(); index++) {
                int number = index + 1;
                putText(zip, "ppt/slides/slide" + number + ".xml", slide(number));
                putText(zip, "ppt/slides/_rels/slide" + number + ".xml.rels",
                        slideRelationships(number));
                putImage(zip, "ppt/media/image" + number + ".png", pages.get(index));
            }
        }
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

    private static String contentTypes(int slideCount) {
        StringBuilder types = new StringBuilder(XML_HEADER)
                .append("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">")
                .append("<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>")
                .append("<Default Extension=\"xml\" ContentType=\"application/xml\"/>")
                .append("<Default Extension=\"png\" ContentType=\"image/png\"/>")
                .append(override("/docProps/core.xml",
                        "application/vnd.openxmlformats-package.core-properties+xml"))
                .append(override("/docProps/app.xml",
                        "application/vnd.openxmlformats-officedocument.extended-properties+xml"))
                .append(override("/ppt/presentation.xml",
                        "application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"))
                .append(override("/ppt/presProps.xml",
                        "application/vnd.openxmlformats-officedocument.presentationml.presProps+xml"))
                .append(override("/ppt/viewProps.xml",
                        "application/vnd.openxmlformats-officedocument.presentationml.viewProps+xml"))
                .append(override("/ppt/theme/theme1.xml",
                        "application/vnd.openxmlformats-officedocument.theme+xml"))
                .append(override("/ppt/slideMasters/slideMaster1.xml",
                        "application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml"))
                .append(override("/ppt/slideLayouts/slideLayout1.xml",
                        "application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml"));
        for (int number = 1; number <= slideCount; number++) {
            types.append(override("/ppt/slides/slide" + number + ".xml",
                    "application/vnd.openxmlformats-officedocument.presentationml.slide+xml"));
        }
        return types.append("</Types>").toString();
    }

    private static String override(String part, String contentType) {
        return "<Override PartName=\"" + part + "\" ContentType=\"" + contentType + "\"/>";
    }

    private static String rootRelationships() {
        return XML_HEADER
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + relationship("rId1",
                        "http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument",
                        "ppt/presentation.xml")
                + relationship("rId2",
                        "http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties",
                        "docProps/core.xml")
                + relationship("rId3", "http://schemas.openxmlformats.org/officeDocument/2006/relationships/extended-properties",
                        "docProps/app.xml")
                + "</Relationships>";
    }

    private static String coreProperties() {
        return XML_HEADER
                + "<cp:coreProperties"
                + " xmlns:cp=\"http://schemas.openxmlformats.org/package/2006/metadata/core-properties\""
                + " xmlns:dc=\"http://purl.org/dc/elements/1.1/\">"
                + "<dc:creator>同绘课堂</dc:creator><cp:lastModifiedBy>同绘课堂</cp:lastModifiedBy>"
                + "</cp:coreProperties>";
    }

    private static String appProperties(int slideCount) {
        return XML_HEADER
                + "<Properties xmlns=\"http://schemas.openxmlformats.org/officeDocument/2006/extended-properties\">"
                + "<Application>同绘课堂</Application>"
                + "<PresentationFormat>Widescreen</PresentationFormat>"
                + "<Slides>" + slideCount + "</Slides><Notes>0</Notes>"
                + "</Properties>";
    }

    private static String presentation(int slideCount) {
        StringBuilder xml = new StringBuilder(XML_HEADER)
                .append("<p:presentation").append(NAMESPACES).append('>')
                .append("<p:sldMasterIdLst><p:sldMasterId id=\"2147483648\" r:id=\"rId1\"/>")
                .append("</p:sldMasterIdLst><p:sldIdLst>");
        for (int index = 0; index < slideCount; index++) {
            xml.append("<p:sldId id=\"").append(256 + index)
                    .append("\" r:id=\"rId").append(index + 2).append("\"/>");
        }
        return xml.append("</p:sldIdLst><p:sldSz cx=\"").append(SLIDE_WIDTH)
                .append("\" cy=\"").append(SLIDE_HEIGHT)
                .append("\"/><p:notesSz cx=\"6858000\" cy=\"9144000\"/>")
                .append("</p:presentation>").toString();
    }

    private static String presentationRelationships(int slideCount) {
        StringBuilder xml = new StringBuilder(XML_HEADER)
                .append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">")
                .append(relationship("rId1",
                        "http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster",
                        "slideMasters/slideMaster1.xml"));
        for (int index = 0; index < slideCount; index++) {
            xml.append(relationship("rId" + (index + 2),
                    "http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide",
                    "slides/slide" + (index + 1) + ".xml"));
        }
        xml.append(relationship("rId" + (slideCount + 2),
                        "http://schemas.openxmlformats.org/officeDocument/2006/relationships/presProps",
                        "presProps.xml"))
                .append(relationship("rId" + (slideCount + 3),
                        "http://schemas.openxmlformats.org/officeDocument/2006/relationships/viewProps",
                        "viewProps.xml"));
        return xml.append("</Relationships>").toString();
    }

    private static String presentationProperties() {
        return XML_HEADER + "<p:presentationPr" + NAMESPACES + ">"
                + "<p:showPr showNarration=\"1\" showAnimation=\"1\">"
                + "<p:present/></p:showPr></p:presentationPr>";
    }

    private static String viewProperties() {
        return XML_HEADER + "<p:viewPr" + NAMESPACES + ">"
                + "<p:normalViewPr><p:restoredLeft sz=\"15620\"/>"
                + "<p:restoredTop sz=\"94660\"/></p:normalViewPr>"
                + "<p:slideViewPr><p:cSldViewPr><p:cViewPr varScale=\"1\">"
                + "<p:scale><a:sx n=\"100\" d=\"100\"/><a:sy n=\"100\" d=\"100\"/></p:scale>"
                + "<p:origin x=\"0\" y=\"0\"/></p:cViewPr></p:cSldViewPr></p:slideViewPr>"
                + "</p:viewPr>";
    }

    private static String emptyRelationships() {
        return XML_HEADER
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"/>";
    }

    private static String slideMaster() {
        return XML_HEADER + "<p:sldMaster" + NAMESPACES + "><p:cSld name=\"Blank\"><p:spTree>"
                + groupProperties()
                + "</p:spTree></p:cSld>"
                + "<p:clrMap bg1=\"lt1\" tx1=\"dk1\" bg2=\"lt2\" tx2=\"dk2\""
                + " accent1=\"accent1\" accent2=\"accent2\" accent3=\"accent3\""
                + " accent4=\"accent4\" accent5=\"accent5\" accent6=\"accent6\""
                + " hlink=\"hlink\" folHlink=\"folHlink\"/>"
                + "<p:sldLayoutIdLst><p:sldLayoutId id=\"2147483649\" r:id=\"rId1\"/>"
                + "</p:sldLayoutIdLst><p:txStyles><p:titleStyle/><p:bodyStyle/>"
                + "<p:otherStyle/></p:txStyles></p:sldMaster>";
    }

    private static String slideMasterRelationships() {
        return XML_HEADER
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + relationship("rId1",
                        "http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout",
                        "../slideLayouts/slideLayout1.xml")
                + relationship("rId2",
                        "http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme",
                        "../theme/theme1.xml")
                + "</Relationships>";
    }

    private static String slideLayout() {
        return XML_HEADER + "<p:sldLayout" + NAMESPACES
                + " type=\"blank\" preserve=\"1\"><p:cSld name=\"Blank\"><p:spTree>"
                + groupProperties()
                + "</p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/>"
                + "</p:clrMapOvr></p:sldLayout>";
    }

    private static String slideLayoutRelationships() {
        return XML_HEADER
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + relationship("rId1",
                        "http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster",
                        "../slideMasters/slideMaster1.xml")
                + "</Relationships>";
    }

    private static String slide(int number) {
        return XML_HEADER + "<p:sld" + NAMESPACES + "><p:cSld><p:spTree>"
                + groupProperties()
                + "<p:pic><p:nvPicPr><p:cNvPr id=\"2\" name=\"Page " + number + "\"/>"
                + "<p:cNvPicPr><a:picLocks noChangeAspect=\"1\"/></p:cNvPicPr><p:nvPr/>"
                + "</p:nvPicPr><p:blipFill><a:blip r:embed=\"rId1\"/><a:stretch>"
                + "<a:fillRect/></a:stretch></p:blipFill><p:spPr><a:xfrm>"
                + "<a:off x=\"0\" y=\"0\"/><a:ext cx=\"" + SLIDE_WIDTH
                + "\" cy=\"" + SLIDE_HEIGHT + "\"/></a:xfrm>"
                + "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom>"
                + "</p:spPr></p:pic></p:spTree></p:cSld>"
                + "<p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sld>";
    }

    private static String slideRelationships(int number) {
        return XML_HEADER
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + relationship("rId1",
                        "http://schemas.openxmlformats.org/officeDocument/2006/relationships/image",
                        "../media/image" + number + ".png")
                + relationship("rId2",
                        "http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout",
                        "../slideLayouts/slideLayout1.xml")
                + "</Relationships>";
    }

    private static String groupProperties() {
        return "<p:nvGrpSpPr><p:cNvPr id=\"1\" name=\"\"/><p:cNvGrpSpPr/><p:nvPr/>"
                + "</p:nvGrpSpPr><p:grpSpPr><a:xfrm><a:off x=\"0\" y=\"0\"/>"
                + "<a:ext cx=\"0\" cy=\"0\"/><a:chOff x=\"0\" y=\"0\"/>"
                + "<a:chExt cx=\"0\" cy=\"0\"/></a:xfrm></p:grpSpPr>";
    }

    private static String theme() {
        String fill = "<a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill>";
        String line = "<a:ln w=\"9525\"><a:solidFill><a:schemeClr val=\"phClr\"/>"
                + "</a:solidFill><a:prstDash val=\"solid\"/></a:ln>";
        return XML_HEADER + "<a:theme xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\""
                + " name=\"Office Theme\"><a:themeElements><a:clrScheme name=\"Office\">"
                + "<a:dk1><a:sysClr val=\"windowText\" lastClr=\"000000\"/></a:dk1>"
                + "<a:lt1><a:sysClr val=\"window\" lastClr=\"FFFFFF\"/></a:lt1>"
                + "<a:dk2><a:srgbClr val=\"44546A\"/></a:dk2>"
                + "<a:lt2><a:srgbClr val=\"E7E6E6\"/></a:lt2>"
                + "<a:accent1><a:srgbClr val=\"5B9BD5\"/></a:accent1>"
                + "<a:accent2><a:srgbClr val=\"ED7D31\"/></a:accent2>"
                + "<a:accent3><a:srgbClr val=\"A5A5A5\"/></a:accent3>"
                + "<a:accent4><a:srgbClr val=\"FFC000\"/></a:accent4>"
                + "<a:accent5><a:srgbClr val=\"4472C4\"/></a:accent5>"
                + "<a:accent6><a:srgbClr val=\"70AD47\"/></a:accent6>"
                + "<a:hlink><a:srgbClr val=\"0563C1\"/></a:hlink>"
                + "<a:folHlink><a:srgbClr val=\"954F72\"/></a:folHlink></a:clrScheme>"
                + "<a:fontScheme name=\"Office\"><a:majorFont><a:latin typeface=\"Calibri Light\"/>"
                + "<a:ea typeface=\"Microsoft YaHei\"/><a:cs typeface=\"\"/></a:majorFont>"
                + "<a:minorFont><a:latin typeface=\"Calibri\"/>"
                + "<a:ea typeface=\"Microsoft YaHei\"/><a:cs typeface=\"\"/></a:minorFont>"
                + "</a:fontScheme><a:fmtScheme name=\"Office\"><a:fillStyleLst>"
                + fill + fill + fill + "</a:fillStyleLst><a:lnStyleLst>"
                + line + line + line + "</a:lnStyleLst><a:effectStyleLst>"
                + "<a:effectStyle><a:effectLst/></a:effectStyle>"
                + "<a:effectStyle><a:effectLst/></a:effectStyle>"
                + "<a:effectStyle><a:effectLst/></a:effectStyle>"
                + "</a:effectStyleLst><a:bgFillStyleLst>"
                + fill + fill + fill + "</a:bgFillStyleLst></a:fmtScheme>"
                + "</a:themeElements><a:objectDefaults/><a:extraClrSchemeLst/></a:theme>";
    }

    private static String relationship(String id, String type, String target) {
        return "<Relationship Id=\"" + id + "\" Type=\"" + type + "\" Target=\"" + target + "\"/>";
    }
}
