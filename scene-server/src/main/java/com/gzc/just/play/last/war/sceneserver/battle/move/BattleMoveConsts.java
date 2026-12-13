package com.gzc.just.play.last.war.sceneserver.battle.move;

/** BattleMoveConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class BattleMoveConsts {

    /**
     * 英雄移动速度：对齐 C++ {@code HeroCfg.xml} 的 {@code n32BaseMoveSpeed = 720}。
     * <p>
     * 单位是“世界单位 / 秒”，与 {@code GameUnit#updateMove} 的
     * {@code moveDistance = speed * deltaTime / 1000.0} 以及 C++
     * {@code SSMoveObject::CalculateStepMoveTarget} 的
     * {@code dir * (GetNowMoveSped()/1000) * timeDiffMs} 完全一致。
     * 客户端 {@code ConvertPosToVector3} 是 {@code pos / 100}，所以 720 约等于 7.2 m/s。
     * <p>
     * 早先写成 6.0（注释“m/s 粗略值”）实际是 6 世界单位/秒 = 0.06 m/s，
     * 英雄看上去就是“原地旋转不动”。
     */
    public static final double DEFAULT_MOVE_SPEED = 720.0;

    public static final int PATH_CACHE_MAX_ENTRIES_PER_MAP = 2048;

    /** Tar 模式遇阻后的重寻路节流（避免同一单位每 tick 都跑 A*）。 */
    public static final long REPATH_THROTTLE_MS = 200;

    /** 超出该距离的动态单位不计入动态阻挡。 */
    public static final double DYNAMIC_BLOCK_NEAR_RANGE = 500.0;

    public static final long MOVE_REJECT_STATE_SYNC_INTERVAL_MS = 100;

    /** 当前 Java 侧尚无单位碰撞半径数据，这里先用常量近似。 */
    public static final double DEFAULT_UNIT_RADIUS = 0.40;
    /** 移动方向归一化结果：成功码。 */
    public static final int ERR_OK = 0;
    /** 玩家未进入战斗错误码。 */
    public static final int ERR_NOT_IN_BATTLE = 4;
    /** 非法移动方向错误码。 */
    public static final int ERR_INVALID_DIR = 5;
    /** 方向向量零值判定阈值。 */
    public static final double EPS = 1e-6;

    private BattleMoveConsts() {
    }
}
