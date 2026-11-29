package com.gzc.just.play.last.war.sceneserver.effect;

/** EffectConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class EffectConsts {

    /**
     * 对齐 C++：飞行道具发射后 50ms 内不推进（`OnHeartBeat_CheckSimpleSkillEntityImpact` 的保护）。
     */
    public static final long PROJECTILE_WARMUP_MS = 50L;

    // NotifySkillModelLeading.state：0=开始，1=结束，2=失败（对齐客户端注释）
    public static final int STATE_BEGIN = 0;

    public static final int STATE_END = 1;

    public static final int STATE_FAIL = 2;

    private EffectConsts() {
    }
}
