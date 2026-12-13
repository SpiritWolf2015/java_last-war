package com.gzc.just.play.last.war.sceneserver.passive;

/** PassiveConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class PassiveConsts {

    // C++ 常量：n_cPassiveSkillTriggerNum（lePassiveSkillTriggerType 的容量）
    public static final int C_MAX_TRIGGER = 64;

    /** 攻击方式无法判定（配置入口或单位配置缺失）时的哨兵值，合法攻击方式为 0/1/2。 */
    public static final int ATTACK_WAY_UNKNOWN = -1;
    /** 千分比上限，配置率归一化用。 */
    public static final int PERMILLE_MAX = 1000;

    private PassiveConsts() {
    }
}
