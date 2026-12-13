package com.tonghui.canvas;

import org.jhotdraw.draw.TextHolderFigure;
import org.jhotdraw.draw.tool.TextAreaEditingTool;

/** 编辑已有文本时使用不透明白底浮层，避免底层文字透出形成重影。 */
final class TeachingTextEditingTool extends TextAreaEditingTool {

    private final TeachingText target;

    TeachingTextEditingTool(TeachingText target) {
        super(target);
        this.target = target;
    }

    @Override
    protected void beginEdit(TextHolderFigure textHolder) {
        target.setEditing(true);
        super.beginEdit(textHolder);
    }

    @Override
    protected void endEdit() {
        try {
            super.endEdit();
        } finally {
            target.setEditing(false);
        }
    }
}
