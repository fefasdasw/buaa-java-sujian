package com.tonghui.ui;

import javax.swing.SwingUtilities;
import java.net.ServerSocket;
import java.util.function.BooleanSupplier;

public final class RoomTest {
    private static void await(String step, BooleanSupplier condition) throws Exception {
        long limit = System.nanoTime() + 6_000_000_000L;
        boolean[] ok = {false};
        while (System.nanoTime() < limit) {
            SwingUtilities.invokeAndWait(() -> ok[0] = condition.getAsBoolean());
            if (ok[0]) return;
            Thread.sleep(40);
        }
        throw new AssertionError(step);
    }

    static int count(MainFrame frame) {
        return frame.canvas.getDrawingView().getDrawing().getChildCount();
    }

    public static void main(String[] args) throws Exception {
        if (RoomBar.validIp("256.1.2.3") || !RoomBar.validIp("127.0.0.1"))
            throw new AssertionError("IPv4");
        int port;
        try (ServerSocket reservation = new ServerSocket(0)) {
            port = reservation.getLocalPort();
        }
        MainFrame[] w = new MainFrame[4];
        var slides = args.length == 0 ? java.util.List.<byte[]>of()
                : SlideImport.convert(new java.io.File(args[0]));
        if (args.length > 0 && slides.size() != 2) throw new AssertionError("expected two slides");
        try {
            SwingUtilities.invokeAndWait(() -> {
                TonghuiApp.configureStyle();
                for (int i = 0; i < w.length; i++) {
                    w[i] = new MainFrame();
                    w[i].pack();
                }
                w[0].room.start(true, "", "", port);
            });
            await("host", () -> w[0].room.online() == 1);
            SwingUtilities.invokeAndWait(() -> {
                w[0].setSize(w[0].getMinimumSize());
                w[0].validate();
                for (var component : new javax.swing.JComponent[]{w[0].createClass, w[0].joinClass,
                        w[0].room.grant, w[0].room.revoke, w[0].room.questions.publish,
                        w[0].room.questions.withdraw, w[0].room.questionSeconds,
                        w[0].room.importSlides, w[0].room.jump}) {
                    if (component.getWidth() == 0 || component.getVisibleRect().width < component.getWidth()
                            || component.getVisibleRect().height < component.getHeight())
                        throw new AssertionError("clipped: " + (component instanceof javax.swing.JButton button
                                ? button.getText() : component.getClass().getSimpleName()));
                }
            });
            var ips = RoomBar.localIps();
            await("host address", () -> w[0].room.addresses.isVisible()
                    && (ips.isEmpty() ? "未检测到局域网 IP" : "IP  " + ips.get(0))
                    .equals(w[0].room.addresses.getSelectedItem()));
            SwingUtilities.invokeAndWait(() -> {
                if (!w[0].room.grant.isEnabled() || !w[0].room.revoke.isEnabled())
                    throw new AssertionError("point actions should be available while hosting");
            });
            System.out.println("Host IP candidates: " + ips);
            SwingUtilities.invokeAndWait(() -> {
                w[0].canvas.addRectangle(5, 5, 60, 60);
                w[1].room.start(false, "甲", "127.0.0.1", port);
            });
            await("replay", () -> count(w[1]) == 1 && !w[1].canvas.isEditable());
            await("guest address hidden", () -> !w[1].room.addresses.isVisible());
            await("read-only label", () -> "只读".equals(w[1].room.permission.getText()));
            SwingUtilities.invokeAndWait(() -> {
                var c = w[0].canvas;
                var side = ((java.awt.BorderLayout) c.getLayout()).getLayoutComponent(java.awt.BorderLayout.EAST);
                if (side.isVisible() || w[0].showLayers.isSelected())
                    throw new AssertionError("layers should start closed");
                w[0].showLayers.doClick();
                if (!side.isVisible()) throw new AssertionError("show layers");
                w[0].showLayers.doClick();
                if (side.isVisible()) throw new AssertionError("hide layers again");
            });
            SwingUtilities.invokeAndWait(() -> w[2].room.start(false, "乙", "127.0.0.1", port));
            await("members", () -> w[0].room.online() == 3 && w[1].room.online() == 3
                    && w[2].room.online() == 3 && count(w[2]) == 1);
            SwingUtilities.invokeAndWait(() -> {
                if (!"甲".equals(w[0].room.members.getItemAt(1).toString())
                        || !"乙".equals(w[0].room.members.getItemAt(2).toString()))
                    throw new AssertionError("member list should show nicknames");
                if (!w[1].room.state.getText().startsWith("甲")
                        || w[1].room.state.getText().matches(".*S[0-9]+.*"))
                    throw new AssertionError("student state should show nickname");
            });
            var image = java.io.File.createTempFile("question", ".png");
            image.deleteOnExit();
            javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(120, 60, 1), "png", image);
            SwingUtilities.invokeAndWait(w[0].canvas::newPage);
            await("question page", () -> w[1].canvas.currentPage() == 1
                    && w[2].canvas.currentPage() == 1);
            SwingUtilities.invokeAndWait(() -> {
                w[0].room.questionSeconds.setValue(60);
                w[0].room.questions.publish.doClick();
            });
            await("question", () -> w[0].room.questions.isVisible()
                    && w[1].room.questions.isVisible() && w[2].room.questions.isVisible()
                    && w[1].room.questions.submit.isEnabled()
                    && w[0].room.questions.withdraw.isEnabled()
                    && w[2].canvas.currentPage() == 1 && !w[1].canvas.isEditable()
                    && w[0].canvas.pageCount() == 2 && count(w[0]) == 0);
            SwingUtilities.invokeAndWait(() -> {
                try {
                    w[0].room.questions.attachImage(image);
                } catch (java.io.IOException e) {
                    throw new AssertionError(e);
                }
            });
            await("question image", () -> count(w[0]) == 1 && count(w[1]) == 1
                    && count(w[2]) == 1 && hasQuestionImage(w[0]) && imageHasNoBorder(w[0]));
            SwingUtilities.invokeAndWait(() -> {
                w[1].room.questions.answer.setText("第一次");
                w[1].room.questions.submit.doClick();
                w[2].room.questions.answer.setText("第二位同学");
                w[2].room.questions.submit.doClick();
            });
            await("answers", () -> {
                String teacher = w[0].room.questions.conversation.getText();
                return teacher.contains("甲：第一次") && teacher.contains("乙：第二位同学")
                        && w[1].room.questions.conversation.getText().contains("我：第一次")
                        && w[2].room.questions.conversation.getText().contains("我：第二位同学");
            });
            SwingUtilities.invokeAndWait(() -> {
                String first = w[1].room.questions.conversation.getText();
                String second = w[2].room.questions.conversation.getText();
                if (first.contains("第二位同学") || second.contains("第一次"))
                    throw new AssertionError("students can see each other's answers");
            });
            SwingUtilities.invokeAndWait(() -> {
                w[1].room.questions.answer.setText("修改后");
                w[1].room.questions.submit.doClick();
            });
            await("revision", () -> w[0].room.questions.conversation.getText().contains("甲：修改后"));
            SwingUtilities.invokeAndWait(() -> {
                if (w[2].room.questions.conversation.getText().contains("修改后"))
                    throw new AssertionError("updated answer leaked to another student");
            });
            var presentation = java.io.File.createTempFile("question", ".pptx");
            presentation.deleteOnExit();
            SwingUtilities.invokeAndWait(() -> {
                try {
                    w[0].saveTo(presentation);
                    if (!hasQuestionImage(w[0])
                            || w[0].canvas.getDrawingView().getDrawing().getChildCount() != 1) {
                        throw new AssertionError("missing question image");
                    }
                    if (slideCount(presentation) != w[0].canvas.pageCount())
                        throw new AssertionError("wrong exported slide count");
                } catch (java.io.IOException e) {
                    throw new AssertionError(e);
                }
            });
            SwingUtilities.invokeAndWait(() -> w[3].room.start(false, "甲", "127.0.0.1", port));
            RoomBar teacher = w[0].room;
            BooleanSupplier locked = () -> !w[1].canvas.isEditable() && !w[2].canvas.isEditable()
                    && !w[3].canvas.isEditable() && w[0].canvas.isEditable();
            await("late join online", () -> teacher.online() == 4 && w[3].room.online() == 4);
            await("late join question panel", () -> w[3].room.questions.isVisible());
            await("late join answer enabled", () -> w[3].room.questions.submit.isEnabled());
            SwingUtilities.invokeAndWait(() -> {
                if (w[3].room.questions.conversation.getText().contains("修改后"))
                    throw new AssertionError("late join saw another student's answer");
            });
            await("default read only", locked);
            SwingUtilities.invokeAndWait(() -> {
                if (!"甲".equals(teacher.members.getItemAt(3).toString())
                        || !w[3].room.state.getText().startsWith("甲")
                        || teacher.members.getItemAt(1).toString().matches("S[0-9]+.*"))
                    throw new AssertionError("duplicate nicknames should stay as nicknames");
            });
            SwingUtilities.invokeAndWait(teacher.questions.withdraw::doClick);
            await("withdraw question", () -> !teacher.questions.isVisible()
                    && !teacher.questions.withdraw.isEnabled()
                    && !w[1].room.questions.isVisible()
                    && !w[2].room.questions.isVisible()
                    && !w[3].room.questions.isVisible()
                    && !w[1].room.questions.submit.isEnabled()
                    && !w[2].room.questions.submit.isEnabled()
                    && !w[3].room.questions.submit.isEnabled());
            SwingUtilities.invokeAndWait(() -> {
                teacher.questionSeconds.setValue(2);
                teacher.questions.publish.doClick();
            });
            await("timed question", () -> teacher.questions.isVisible()
                    && w[1].room.questions.isVisible() && w[2].room.questions.isVisible()
                    && w[3].room.questions.isVisible()
                    && teacher.questions.withdraw.isEnabled()
                    && w[1].room.questions.submit.isEnabled()
                    && w[2].room.questions.submit.isEnabled()
                    && w[3].room.questions.submit.isEnabled());
            await("answer timeout", () -> !w[1].room.questions.submit.isEnabled()
                    && !w[2].room.questions.submit.isEnabled()
                    && !w[3].room.questions.submit.isEnabled());
            SwingUtilities.invokeAndWait(teacher.questions.withdraw::doClick);
            await("withdraw expired question", () -> !teacher.questions.isVisible()
                    && !teacher.questions.withdraw.isEnabled()
                    && !w[1].room.questions.isVisible()
                    && !w[2].room.questions.isVisible()
                    && !w[3].room.questions.isVisible());
            SwingUtilities.invokeAndWait(() -> {
                teacher.members.setSelectedIndex(1);
                teacher.grant.doClick();
            });
            await("grant", () -> w[1].canvas.isEditable() && !w[2].canvas.isEditable()
                    && !w[3].canvas.isEditable() && teacher.revoke.isEnabled()
                    && teacher.permission.getText().startsWith("已点名 甲 "));
            SwingUtilities.invokeAndWait(() -> w[1].canvas.addEllipse(10, 10, 80, 80));
            await("broadcast", () -> count(w[0]) == 2 && count(w[2]) == 2);
            SwingUtilities.invokeAndWait(teacher.revoke::doClick);
            await("revoke", locked);
            SwingUtilities.invokeAndWait(() -> {
                teacher.seconds.setValue(1);
                teacher.members.setSelectedIndex(3);
                if (!"S3".equals(teacher.selectedId()))
                    throw new AssertionError("wrong selected student: " + teacher.selectedId());
                teacher.grant.doClick();
            });
            await("same nickname", () -> w[3].canvas.isEditable() && !w[1].canvas.isEditable());
            await("expiry", locked);
            SwingUtilities.invokeAndWait(teacher.everyone::doClick);
            await("everyone", () -> w[1].canvas.isEditable() && w[2].canvas.isEditable()
                    && w[3].canvas.isEditable());
            if (!slides.isEmpty()) {
                SwingUtilities.invokeAndWait(() -> w[0].canvas.appendSlides(slides));
                await("presentation", () -> w[1].canvas.currentPage() == 2 && count(w[1]) == 1
                        && w[2].canvas.currentPage() == 2 && w[3].canvas.currentPage() == 2);
                SwingUtilities.invokeAndWait(() -> w[1].canvas.addText("第一页批注", 15, 15));
                await("annotation", () -> count(w[0]) == 2 && count(w[3]) == 2);
                SwingUtilities.invokeAndWait(() -> w[0].canvas.gotoPage(3));
                await("second slide", () -> w[2].canvas.currentPage() == 3 && count(w[2]) == 1);
                SwingUtilities.invokeAndWait(() -> w[0].canvas.gotoPage(2));
                await("back", () -> w[2].canvas.currentPage() == 2 && count(w[2]) == 2);
                SwingUtilities.invokeAndWait(() -> {
                    try {
                        w[0].saveTo(presentation);
                        if (slideCount(presentation) != w[0].canvas.pageCount())
                            throw new AssertionError("wrong exported slide count");
                        if (count(w[0]) != 2) throw new AssertionError("annotations lost during export");
                        w[0].canvas.gotoPage(3);
                        if (count(w[0]) != 1) throw new AssertionError("page isolation");
                    } catch (java.io.IOException e) {
                        throw new AssertionError(e);
                    }
                    w[0].canvas.gotoPage(1);
                });
                await("question restored", () -> count(w[1]) == 2 && count(w[2]) == 2);
                System.out.println("PASS: PPTX export, follow, annotations, page isolation");
            }
            SwingUtilities.invokeAndWait(teacher.teacherOnly::doClick);
            await("teacher only", locked);
            SwingUtilities.invokeAndWait(w[3].room::disconnect);
            SwingUtilities.invokeAndWait(w[1].room::disconnect);
            await("leave", () -> w[0].room.online() == 2 && w[2].room.online() == 2);
            int beforeIsolation = count(w[2]);
            SwingUtilities.invokeAndWait(() -> w[0].canvas.addLine(0, 0, 30, 30));
            await("isolation", () -> count(w[1]) == beforeIsolation
                    && count(w[2]) == beforeIsolation + 1);
            SwingUtilities.invokeAndWait(w[0].room::disconnect);
            await("disconnect", () -> w[2].room.online() == 0 && w[2].canvas.isEditable());
            System.out.println("PASS: optional image/no border, timed answer, withdraw, read-only answers, revision, replay, grant, revoke, expiry, all, disconnect");
        } finally {
            SwingUtilities.invokeAndWait(() -> {
                for (MainFrame frame : w) if (frame != null) frame.dispose();
            });
        }
    }

    private static boolean hasQuestionImage(MainFrame frame) {
        return frame.canvas.getDrawingView().getDrawing().getFiguresFrontToBack().stream()
                .anyMatch(f -> f instanceof org.jhotdraw.draw.ImageFigure imageFigure
                        && imageFigure.getBufferedImage() != null && !f.isSelectable());
    }

    private static boolean imageHasNoBorder(MainFrame frame) {
        return frame.canvas.getDrawingView().getDrawing().getFiguresFrontToBack().stream()
                .filter(f -> f instanceof org.jhotdraw.draw.ImageFigure)
                .map(f -> f.get(org.jhotdraw.draw.AttributeKeys.STROKE_COLOR))
                .allMatch(c -> c == null || c.getAlpha() == 0);
    }

    private static long slideCount(java.io.File file) throws java.io.IOException {
        try (var zip = new java.util.zip.ZipFile(file)) {
            return zip.stream()
                    .filter(entry -> entry.getName().matches("ppt/slides/slide\\d+\\.xml"))
                    .count();
        }
    }
}
