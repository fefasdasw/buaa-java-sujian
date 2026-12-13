package com.tonghui.canvas;

import org.jhotdraw.draw.DefaultDrawing;
import org.jhotdraw.draw.Figure;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;
import java.util.Map;

/** 课堂工程的可序列化快照。 */
public final class CanvasProject implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    public final List<DefaultDrawing> pages;
    public final int currentPage;
    public final Map<String, Figure> figuresById;
    public final Map<String, Integer> pageByFigureId;
    List<PageLayers> layers;

    public CanvasProject(List<DefaultDrawing> pages, int currentPage,
                         Map<String, Figure> figuresById,
                         Map<String, Integer> pageByFigureId) {
        this.pages = pages;
        this.currentPage = currentPage;
        this.figuresById = figuresById;
        this.pageByFigureId = pageByFigureId;
    }
}
