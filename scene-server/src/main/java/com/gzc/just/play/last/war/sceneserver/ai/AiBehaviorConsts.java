package com.gzc.just.play.last.war.sceneserver.ai;

/** AiBehaviorConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class AiBehaviorConsts {

    public static final float MIN_THREAT_EPSILON = 0.01f;

    /**
     * 对齐 C++ `c_n32PathPointWatchDist = 250`（`SceneServer/SSBattleMgr/stdafx.h:250`）：
     * 小兵走到距当前路径点 250 以内即认为「已看到该点」，游标推进到下一个路径点。
     */
    public static final float SOLDIER_PATH_POINT_WATCH_DIST = 250.0f;
    /** 英雄 AI 心跳 tick 间隔（毫秒）。 */
    public static final long AI_TICK_INTERVAL_MS = 100L;

    private AiBehaviorConsts() {
    }
}
