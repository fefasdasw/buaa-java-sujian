package com.tonghui.canvas;

import org.jhotdraw.draw.TextAreaFigure;
import org.jhotdraw.draw.handle.Handle;
import org.jhotdraw.draw.handle.RotateHandle;
import org.jhotdraw.draw.tool.Tool;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.io.Serial;
import java.util.Collection;

/** 可真正旋转的课堂文本。 */
class TeachingText extends TextAreaFigure implements RotatableFigure {

    @Serial
    private static final long serialVersionUID = 1L;

    private double rotation;
    private boolean editing;

    TeachingText() {
    }

    TeachingText(String text) {
        super(text);
    }

    @Override
    public Rectangle2D.Double getBaseBounds() {
        return super.getBounds();
    }

    @Override
    public double getRotationRadians() {
        return rotation;
    }

    void setEditing(boolean editing) {
        this.editing = editing;
    }

    @Override
    public Color getFillColor() {
        return editing ? Color.WHITE : super.getFillColor();
    }

    @Override
    protected void drawText(Graphics2D g) {
        if (!editing) {
            super.drawText(g);
        }
    }

    @Override
    public Tool getTool(Point2D.Double p) {
        if (isEditable() && contains(p)) {
            return new TeachingTextEditingTool(this);
        }
        return null;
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
    protected Rectangle2D.Double getFigureDrawingArea() {
        Rectangle2D.Double area = super.getFigureDrawingArea();
        if (rotation == 0) {
            return area;
        }
        Rectangle2D.Double base = super.getBounds();
        return RotationSupport.rotatedBounds(
                area, base.getCenterX(), base.getCenterY(), rotation);
    }

    @Override
    public boolean figureContains(Point2D.Double p) {
        if (rotation == 0) {
            return super.figureContains(p);
        }
        Rectangle2D.Double base = super.getBounds();
        return super.figureContains(RotationSupport.rotate(
                p, base.getCenterX(), base.getCenterY(), -rotation));
    }

    @Override
    protected void drawFigure(Graphics2D g) {
        RotationSupport.draw(g, super.getBounds(), rotation, super::drawFigure);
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
