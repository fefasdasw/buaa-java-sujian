package com.tonghui.canvas;

import org.jhotdraw.draw.LineFigure;
import org.jhotdraw.draw.handle.Handle;
import org.jhotdraw.draw.handle.RotateHandle;

import java.io.Serial;
import java.util.Collection;

/** 带旋转手柄的课堂直线；旋转直接作用于两个端点。 */
class TeachingLine extends LineFigure {

    @Serial
    private static final long serialVersionUID = 1L;

    TeachingLine() {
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
