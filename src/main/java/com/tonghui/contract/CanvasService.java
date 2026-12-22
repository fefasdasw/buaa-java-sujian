package com.tonghui.contract;

import java.io.File;

/**
 * 画布服务（A 实现，B/C 调用）。第 0 步冻结契约，见立项方案 4.6⑤。
 * B 不实现本接口，仅在联调/自测中用 FakeCanvasService 验证远端操作应用。
 */
public interface CanvasService {

    /** 切换画布可编辑状态（只读 / 可批注）。 */
    void setEditable(boolean editable);

    /** 在指定页加入一张图片（题目图 / PPT 页）；返回图形 id。 */
    String addImageFigure(File image, int page);

    /** 新建一页并把当前页切到新页。 */
    void newPage();

    /** 跳转到第 page 页（从 0 开始）。 */
    void gotoPage(int page);

    /** 总页数。 */
    int pageCount();

    /** 应用一条远端操作（B 收到远端 Operation 后交由此方法落地）。 */
    void applyRemote(Operation op);

    /** 按扩展名导出 PPTX、PDF、Word（.docx）；PNG 导出当前页。 */
    void save(File f);

    /** 导出当前页为 PNG。 */
    void exportPng(File f);

    /** 注册本地操作监听（A 产生本地操作时回调，B 借此上行）。 */
    void addListener(CanvasListener l);
}
