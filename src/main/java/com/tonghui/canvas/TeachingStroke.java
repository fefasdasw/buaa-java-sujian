package com.tonghui.canvas;

import org.jhotdraw.draw.AttributeKeys;
import org.jhotdraw.draw.BezierFigure;
import org.jhotdraw.draw.handle.Handle;
import org.jhotdraw.draw.handle.TransformHandleKit;
import org.jhotdraw.geom.BezierPath;

import java.awt.BasicStroke;
import java.awt.geom.Point2D;
import java.io.Serial;
import java.util.Collection;
import java.util.LinkedList;
import java.util.List;

/** 自由画笔轨迹，保留为可编辑的矢量路径。 */
class TeachingStroke extends BezierFigure {

    @Serial
    private static final long serialVersionUID = 1L;

    TeachingStroke() {
        set(AttributeKeys.STROKE_CAP, BasicStroke.CAP_ROUND);
        set(AttributeKeys.STROKE_JOIN, BasicStroke.JOIN_ROUND);
        set(AttributeKeys.UNCLOSED_PATH_FILLED, false);
    }

    void setStrokePoints(List<Point2D.Double> points) {
        BezierPath path = new BezierPath();
        int count = points.size();
        for (int i = 0; i < count; i++) {
            Point2D.Double point = points.get(i);
            BezierPath.Node node = new BezierPath.Node(point);
            if (count > 1) {
                Point2D.Double previous = i == 0 ? point : points.get(i - 1);
                Point2D.Double next = i == count - 1 ? point : points.get(i + 1);
                double divisor = i == 0 || i == count - 1 ? 3.0 : 6.0;
                double dx = (next.x - previous.x) / divisor;
                double dy = (next.y - previous.y) / divisor;
                if (i > 0) {
                    node.mask |= BezierPath.C1_MASK;
                    node.setControlPoint(1, new Point2D.Double(point.x - dx, point.y - dy));
                }
                if (i < count - 1) {
                    node.mask |= BezierPath.C2_MASK;
                    node.setControlPoint(2, new Point2D.Double(point.x + dx, point.y + dy));
                }
            }
            path.add(node);
        }
        setBezierPath(path);
    }

    @Override
    public Collection<Handle> createHandles(int detailLevel) {
        if (detailLevel != 0) return super.createHandles(detailLevel);
        Collection<Handle> handles = new LinkedList<>();
        TransformHandleKit.addTransformHandles(this, handles);
        return handles;
    }
}
