package com.tonghui.contract;

/** 课堂角色。 */
public enum Role {
    TEACHER,
    STUDENT;

    public static Role parse(String s) {
        if (s != null && s.equalsIgnoreCase("TEACHER")) {
            return TEACHER;
        }
        return STUDENT;
    }
}
