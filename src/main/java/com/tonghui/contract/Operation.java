package com.tonghui.contract;

/**
 * 画布操作消息（第 0 步冻结契约，见立项方案 4.6⑤）。
 * B 只负责传输、排序与权限校验，不改变 json 语义。
 *
 * @param type     操作类型，如 ADD / MOVE / RESIZE / DELETE / TEXT / IMAGE
 * @param figureId 目标图形唯一 id（新增操作可为空，由画布分配）
 * @param json     图形属性等载荷（B 视为不透明字符串，不解析）
 * @param author   操作发起者 id（教师为 "teacher"，学生为服务端分配的 id）
 * @param seq      服务端分配的全局递增序号（本地创建时为 0，服务端盖章）
 */
public record Operation(String type, String figureId, String json, String author, long seq) {

    public Operation {
        if (type == null || type.isBlank()) {
            throw new IllegalArgumentException("Operation.type 不能为空");
        }
    }

    public static Operation of(String type, String figureId, String json, String author) {
        return new Operation(type, figureId, json, author, 0L);
    }

    public Operation withSeq(long newSeq) {
        return new Operation(type, figureId, json, author, newSeq);
    }

    public Operation withAuthor(String newAuthor) {
        return new Operation(type, figureId, json, newAuthor, seq);
    }
}
