package com.gzc.just.play.last.war.sceneserver.config;

/**
 * 对齐 C++ `ESkillReleaseWay`。
 * LEGACY 表示沿用历史 Java 的 requiresTarget 规则，不额外施加 release-way 约束。
 */
public enum ReleaseWay {
    LEGACY(-1), NO_TARGET(0), NEED_TARGET_NO_TURN(1), NEED_TARGET(2), AUTO(3);

    final int code;

    ReleaseWay(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    public static ReleaseWay fromCode(int code) {
        for (ReleaseWay c : values()) {
            if (c.code == code) {
                return c;
            }
        }
        return LEGACY;
    }
}
