package com.gzc.just.play.last.war.sceneserver.config;

/**
 * 对齐 C++ `ESkillTargetCate`。
 */
public enum SkillTargetCate {
    NONE(0), SELF(1), TEAM_MEMBER(2), TEAM_MEMBER_WITHOUT_SELF(3), ENEMY(4), ALL_OBJECT(5), ALL_FRIEND_UNIT(6);

    final int code;

    SkillTargetCate(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    public static SkillTargetCate fromCode(int code) {
        for (SkillTargetCate c : values()) {
            if (c.code == code) {
                return c;
            }
        }
        return NONE;
    }
}
