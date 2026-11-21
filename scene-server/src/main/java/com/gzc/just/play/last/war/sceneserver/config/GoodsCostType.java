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
        return switch (code) {
            case 1 -> PERSONAL;
            case 2 -> TEAM;
            default -> INVALID;
        };
    }
}
