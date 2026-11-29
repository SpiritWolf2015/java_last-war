package com.gzc.just.play.last.war.centralserver.battle;

/** CentralBattleConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class CentralBattleConsts {

    static final int FIRST_VICTORY_ID = 10001;

    static final int TOTAL_VICTORY_ID = 10002;

    static final int TOTAL_KILLS_ID = 10003;

    /** Async 态超时阈值（毫秒）；配置值非法时回退默认 */
    public static final long DEFAULT_ASYNC_TIMEOUT_MILLIS = 30_000L;

    /** 兜底扫描周期（毫秒） */
    public static final long ASYNC_GUARD_INTERVAL_MILLIS = 5_000L;

    public static final int EXP_TIMELINE_BEGIN = 20;

    public static final int EXP_TIMELINE_END = 40;

    public static final int EXP_TIME_FIXED = 20;

    public static final double WIN_EXP_LV_POWER = 1.3D;

    public static final int WIN_EXP_TIME_COEF = 2;

    public static final int WIN_EXP_LV_COEF = 2;

    public static final int WIN_EXP_BASE = 125;

    public static final double LOSE_EXP_LV_POWER = 1.1D;

    public static final int LOSE_EXP_TIME_COEF = 1;

    public static final int LOSE_EXP_LV_COEF = 1;

    public static final int LOSE_EXP_BASE = 100;

    public static final int GOLD_TIMELINE_BEGIN = 10;

    public static final int GOLD_TIMELINE_MID = 20;

    public static final int GOLD_TIMELINE_END = 55;

    public static final int GOLD_TIME_FIXED = 20;

    public static final int FIRST_WIN_GOLD_TIME_COEF_ONE = 20;

    public static final int FIRST_WIN_GOLD_BASE = 200;

    public static final int FIRST_WIN_GOLD_TIME_COEF_TWO = 2;

    public static final int WIN_GOLD_TIME_COEF = 10;

    public static final int WIN_GOLD_BASE = 100;

    public static final int LOSE_GOLD_TIME_COEF = 3;

    public static final int LOSE_GOLD_BASE = 30;

    private CentralBattleConsts() {
    }
}
