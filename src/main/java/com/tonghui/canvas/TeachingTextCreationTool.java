package com.tonghui.canvas;

import org.jhotdraw.draw.TextHolderFigure;
import org.jhotdraw.draw.AttributeKey;
import org.jhotdraw.draw.tool.TextAreaCreationTool;

import java.awt.Dimension;
import java.util.Map;

/** 新建文本时使用不透明白底浮层，避免底层文字透出形成重影。 */
final class TeachingTextCreationTool extends TextAreaCreationTool {

    private TeachingText editingText;

    TeachingTextCreationTool() {
        super(new TeachingText(""));
        minimalSize = new Dimension(640, 44);
    }

    TeachingTextCreationTool(TeachingText prototype,
                             Map<AttributeKey, Object> attributes) {
        super(prototype, attributes);
        minimalSize = new Dimension(640, 44);
    }

    @Override
    protected void beginEdit(TextHolderFigure textHolder) {
        if (textHolder instanceof TeachingText text) {
            editingText = text;
            text.setEditing(true);
        }
        super.beginEdit(textHolder);
    }

    @Override
    protected void endEdit() {
        try {
            super.endEdit();
        } finally {
            if (editingText != null) {
                editingText.setEditing(false);
                editingText = null;
            }
        }
    }
}
