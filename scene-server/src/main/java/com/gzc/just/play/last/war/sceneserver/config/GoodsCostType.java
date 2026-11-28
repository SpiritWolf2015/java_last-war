package com.gzc.just.play.last.war.sceneserver.config;

/** GoodsCostType（自 UnitConfigManager 拆分出的顶层类型）。 */
public enum GoodsCostType {
    INVALID(0), PERSONAL(1), TEAM(2);

    final int code;

    GoodsCostType(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    public static GoodsCostType fromCode(int code) {
        var switchKey = code;
        if (switchKey == 1) {
            return PERSONAL;
        } else if (switchKey == 2) {
            return TEAM;
        }
        return INVALID;
    }
}
