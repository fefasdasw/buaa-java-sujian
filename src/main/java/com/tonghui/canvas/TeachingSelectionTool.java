package com.tonghui.canvas;

import org.jhotdraw.draw.DrawingView;
import org.jhotdraw.draw.Figure;
import org.jhotdraw.draw.TextHolderFigure;
import org.jhotdraw.draw.tool.SelectionTool;
import org.jhotdraw.draw.tool.Tool;

import java.awt.Point;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;

/**
 * 选择工具：已选中的文本再次单击即可编辑，未选中的文本双击进入编辑。
 */
final class TeachingSelectionTool extends SelectionTool {

    private Figure pressedText;
    private boolean pressedTextWasSelected;
    private Point pressedPoint;

    @Override
    public void mousePressed(MouseEvent e) {
        DrawingView view = getView();
        pressedText = null;
        pressedTextWasSelected = false;
        pressedPoint = e.getPoint();
        if (view != null && view.isEnabled() && e.getButton() == MouseEvent.BUTTON1) {
            Figure figure = view.findFigure(e.getPoint());
            if (figure instanceof TextHolderFigure && view.findHandle(e.getPoint()) == null) {
                pressedText = figure;
                pressedTextWasSelected = view.getSelectedFigures().contains(figure);
            }
        }
        super.mousePressed(e);
    }

    @Override
    public void mouseClicked(MouseEvent e) {
        super.mouseClicked(e);
        if (e.isConsumed() || e.getButton() != MouseEvent.BUTTON1
                || (e.getModifiersEx() & (InputEvent.SHIFT_DOWN_MASK
                | InputEvent.CTRL_DOWN_MASK | InputEvent.ALT_DOWN_MASK)) != 0
                || pressedText == null || !pressedTextWasSelected
                || !isClickWithoutDrag(e)) {
            return;
        }
        DrawingView view = getView();
        if (view == null || !view.isEnabled() || view.findHandle(e.getPoint()) != null
                || !view.getSelectedFigures().contains(pressedText)) {
            return;
        }
        Point2D.Double p = view.viewToDrawing(e.getPoint());
        Tool tool = pressedText.getTool(p);
        if (tool != null) {
            setTracker(tool);
            tool.mousePressed(e);
            e.consume();
        }
    }

    private boolean isClickWithoutDrag(MouseEvent e) {
        if (pressedPoint == null) {
            return false;
        }
        int dx = e.getX() - pressedPoint.x;
        int dy = e.getY() - pressedPoint.y;
        return dx * dx + dy * dy <= 25;
    }
}
