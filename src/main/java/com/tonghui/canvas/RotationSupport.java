package com.tonghui.canvas;

import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.function.Consumer;

/** 旋转图形的公共几何计算。 */
final class RotationSupport {

    private static final double EPS = 1e-9;

    private RotationSupport() {
    }

    /**
     * 判断变换是否只包含旋转（不包含平移/缩放）。
     * 旋转变换的线性部分必须是单位正交矩阵；纯平移的旋转角为 0，会被排除。
     */
    static boolean isPureRotation(AffineTransform tx) {
        double scaleX = tx.getScaleX();
        double scaleY = tx.getScaleY();
        double shearX = tx.getShearX();
        double shearY = tx.getShearY();
        double angle = Math.atan2(shearY, scaleX);
        return Math.abs(angle) > 1e-7
                && Math.abs(scaleX - scaleY) < 1e-6
                && Math.abs(shearX + shearY) < 1e-6
                && Math.abs(scaleX * scaleX + shearY * shearY - 1.0) < 1e-6;
    }

    static double angle(AffineTransform tx) {
        return Math.atan2(tx.getShearY(), tx.getScaleX());
    }

    static Rectangle2D.Double rotatedBounds(Rectangle2D.Double r, double radians) {
        return rotatedBounds(r, r.getCenterX(), r.getCenterY(), radians);
    }

    static Rectangle2D.Double rotatedBounds(Rectangle2D.Double r,
                                            double centerX, double centerY,
                                            double radians) {
        if (Math.abs(radians) < EPS) {
            return new Rectangle2D.Double(r.x, r.y, r.width, r.height);
        }
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        double[] xs = {r.getMinX(), r.getMaxX(), r.getMaxX(), r.getMinX()};
        double[] ys = {r.getMinY(), r.getMinY(), r.getMaxY(), r.getMaxY()};
        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < 4; i++) {
            double dx = xs[i] - centerX;
            double dy = ys[i] - centerY;
            double x = centerX + dx * cos - dy * sin;
            double y = centerY + dx * sin + dy * cos;
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            maxX = Math.max(maxX, x);
            maxY = Math.max(maxY, y);
        }
        return new Rectangle2D.Double(minX, minY, maxX - minX, maxY - minY);
    }

    static Point2D.Double rotate(Point2D.Double p,
                                 double centerX, double centerY,
                                 double radians) {
        if (Math.abs(radians) < EPS) {
            return new Point2D.Double(p.x, p.y);
        }
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        double dx = p.x - centerX;
        double dy = p.y - centerY;
        return new Point2D.Double(
                centerX + dx * cos - dy * sin,
                centerY + dx * sin + dy * cos);
    }

    /** 按旧外接框到新外接框的缩放/平移，调整未旋转的本地边界。 */
    static Rectangle2D.Double scale(Rectangle2D.Double base,
                                    Rectangle2D.Double oldBounds,
                                    Rectangle2D.Double newBounds) {
        if (oldBounds.width <= EPS || oldBounds.height <= EPS) {
            return new Rectangle2D.Double(base.x, base.y, base.width, base.height);
        }
        double scaleX = newBounds.width / oldBounds.width;
        double scaleY = newBounds.height / oldBounds.height;
        AffineTransform tx = new AffineTransform();
        tx.translate(newBounds.getCenterX(), newBounds.getCenterY());
        tx.scale(scaleX, scaleY);
        tx.translate(-oldBounds.getCenterX(), -oldBounds.getCenterY());
        Rectangle2D.Double result = new Rectangle2D.Double();
        result.setRect(tx.createTransformedShape(base).getBounds2D());
        return result;
    }

    static void draw(Graphics2D g, Rectangle2D.Double baseBounds,
                     double radians, Consumer<Graphics2D> painter) {
        if (Math.abs(radians) < EPS) {
            painter.accept(g);
            return;
        }
        Graphics2D rotated = (Graphics2D) g.create();
        try {
            rotated.rotate(radians, baseBounds.getCenterX(), baseBounds.getCenterY());
            painter.accept(rotated);
        } finally {
            rotated.dispose();
        }
    }

    /** 旋转撤销栈使用的快照：本地几何 + 旋转角。 */
    record Snapshot(Object geometry, double radians) {
    }
}
