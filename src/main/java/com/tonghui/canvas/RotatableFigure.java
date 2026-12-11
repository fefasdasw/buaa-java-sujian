package com.tonghui.canvas;

import java.awt.geom.Rectangle2D;

/**
 * 支持绕自身中心旋转的课堂图形。
 *
 * <p>JHotDraw 自带的矩形/椭圆在 {@code transform} 时只会改写外接框，
 * 因此 A 部分用这个接口补充真正的旋转属性。{@code getBaseBounds()}
 * 返回未旋转的本地边界，供 Operation 同步使用；{@code getBounds()}
 * 返回旋转后的外接框，供选择手柄和重绘使用。</p>
 */
interface RotatableFigure {

    Rectangle2D.Double getBaseBounds();

    double getRotationRadians();

    void setRotationRadians(double radians);
}
