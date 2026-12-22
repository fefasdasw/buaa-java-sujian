package com.tonghui.canvas;

import org.jhotdraw.draw.BezierFigure;
import org.jhotdraw.draw.tool.BezierTool;

import java.awt.Graphics2D;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;

/** 连续画笔工具：对鼠标轨迹进行密集插值与平滑，避免稀疏事件连成长直线。 */
final class TeachingStrokeTool extends BezierTool {
    private final List<Point2D.Double> points = new ArrayList<>();
    private Point2D.Double last;

    TeachingStrokeTool(TeachingStroke prototype) {
        super(prototype);
    }

    @Override
    public void mousePressed(MouseEvent event) {
        super.mousePressed(event);
        TeachingStroke figure = (TeachingStroke) getCreatedFigure();
        points.clear();
        last = viewToDrawing(event.getPoint());
        points.add(last);
        figure.willChange();
        figure.setStrokePoints(points);
        figure.changed();
    }

    @Override
    public void mouseDragged(MouseEvent event) {
        BezierFigure figure = (BezierFigure) getCreatedFigure();
        if (figure == null) return;
        if (append(viewToDrawing(event.getPoint()))) {
            figure.willChange();
            ((TeachingStroke) figure).setStrokePoints(points);
            figure.changed();
        }
    }

    @Override
    public void mouseReleased(MouseEvent event) {
        BezierFigure figure = (BezierFigure) getCreatedFigure();
        if (figure == null) {
            isWorking = false;
            return;
        }
        if (append(viewToDrawing(event.getPoint()))) {
            figure.willChange();
            ((TeachingStroke) figure).setStrokePoints(points);
            figure.changed();
        }
        createdFigure = null;
        points.clear();
        last = null;
        isWorking = false;
        if (figure.getNodeCount() < 2) {
            getDrawing().remove(figure);
            return;
        }
        finishCreation(figure, getView());
        getView().clearSelection();
    }

    private boolean append(Point2D.Double next) {
        if (last == null) {
            last = next;
            points.add(next);
            return true;
        }
        double distance = last.distance(next);
        if (distance < 0.01) return false;
        double spacing = Math.max(1.5, 2.0 / Math.max(0.1, getView().getScaleFactor()));
        int steps = Math.max(1, (int) Math.ceil(distance / spacing));
        Point2D.Double from = last;
        for (int i = 1; i <= steps; i++) {
            double ratio = i / (double) steps;
            points.add(new Point2D.Double(
                    from.x + (next.x - from.x) * ratio,
                    from.y + (next.y - from.y) * ratio));
        }
        last = next;
        return true;
    }

    @Override
    public void draw(Graphics2D graphics) {
        // The live figure itself is updated and repainted while the mouse is dragged.
    }
}
