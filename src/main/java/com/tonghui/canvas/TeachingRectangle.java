package com.tonghui.canvas;

import org.jhotdraw.draw.RectangleFigure;
import org.jhotdraw.draw.handle.Handle;
import org.jhotdraw.draw.handle.RotateHandle;

import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.io.Serial;
import java.util.Collection;

/** 可真正旋转的课堂矩形。 */
class TeachingRectangle extends RectangleFigure implements RotatableFigure {

    @Serial
    private static final long serialVersionUID = 1L;

    private double rotation;

    TeachingRectangle() {
    }

    TeachingRectangle(double x, double y, double width, double height) {
        super(x, y, width, height);
    }

    @Override
    public Rectangle2D.Double getBaseBounds() {
        return super.getBounds();
    }

    @Override
    public double getRotationRadians() {
        return rotation;
    }

    @Override
    public void setRotationRadians(double radians) {
        rotation = radians;
    }

    @Override
    public Rectangle2D.Double getBounds() {
        return RotationSupport.rotatedBounds(super.getBounds(), rotation);
    }

    @Override
    public Rectangle2D.Double getDrawingArea() {
        Rectangle2D.Double area = super.getDrawingArea();
        if (rotation == 0) {
            return area;
        }
        Rectangle2D.Double base = super.getBounds();
        return RotationSupport.rotatedBounds(
                area, base.getCenterX(), base.getCenterY(), rotation);
    }

    @Override
    public boolean contains(Point2D.Double p) {
        if (rotation == 0) {
            return super.contains(p);
        }
        Rectangle2D.Double base = super.getBounds();
        return super.contains(RotationSupport.rotate(
                p, base.getCenterX(), base.getCenterY(), -rotation));
    }

    @Override
    public void draw(Graphics2D g) {
        RotationSupport.draw(g, super.getBounds(), rotation, super::draw);
    }

    @Override
    public void transform(AffineTransform tx) {
        if (RotationSupport.isPureRotation(tx)) {
            rotation += RotationSupport.angle(tx);
            return;
        }
        super.transform(tx);
    }

    @Override
    public void setBounds(Point2D.Double anchor, Point2D.Double lead) {
        if (rotation == 0) {
            super.setBounds(anchor, lead);
            return;
        }
        Rectangle2D.Double target = new Rectangle2D.Double(
                Math.min(anchor.x, lead.x), Math.min(anchor.y, lead.y),
                Math.abs(lead.x - anchor.x), Math.abs(lead.y - anchor.y));
        Rectangle2D.Double scaled = RotationSupport.scale(
                super.getBounds(), getBounds(), target);
        super.setBounds(
                new Point2D.Double(scaled.x, scaled.y),
                new Point2D.Double(scaled.x + scaled.width, scaled.y + scaled.height));
    }

    @Override
    public Object getTransformRestoreData() {
        return new RotationSupport.Snapshot(super.getTransformRestoreData(), rotation);
    }

    @Override
    public void restoreTransformTo(Object geometry) {
        RotationSupport.Snapshot snapshot = (RotationSupport.Snapshot) geometry;
        super.restoreTransformTo(snapshot.geometry());
        rotation = snapshot.radians();
    }

    @Override
    public Collection<Handle> createHandles(int detailLevel) {
        Collection<Handle> handles = super.createHandles(detailLevel);
        if (detailLevel == 0) {
            handles.add(new RotateHandle(this));
        }
        return handles;
    }
}
