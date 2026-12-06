package com.tonghui.contract;

/**
 * 批注权限模式（粗粒度三档，见范围控制）。
 * <ul>
 *   <li>TEACHER_ONLY：仅教师可批注，学生只读</li>
 *   <li>POINTED：仅被点名的学生临时可批注，其余只读</li>
 *   <li>ALL_CAN_DRAW：全员可批注</li>
 * </ul>
 */
public enum Mode {
    TEACHER_ONLY,
    POINTED,
    ALL_CAN_DRAW;

    public static Mode parse(String s) {
        if (s == null) {
            return TEACHER_ONLY;
        }
        try {
            return valueOf(s.trim());
        } catch (IllegalArgumentException e) {
            return TEACHER_ONLY;
        }
    }
}
