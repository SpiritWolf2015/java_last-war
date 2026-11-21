package com.gzc.just.play.last.war.sceneserver.config;

/**
 * 净化类型（对齐 C++ `EPurificationType`）。
 */
public enum PurificationType {
    NONE(0), BY_TYPE(1), BY_ID(2), BY_EFFECT(3);

    final int code;

    PurificationType(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    public static PurificationType fromCode(int code) {
        for (PurificationType t : values()) {
            if (t.code == code) {
                return t;
            }
        }
        return NONE;
    }
}
