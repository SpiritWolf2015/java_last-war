package com.gzc.just.play.last.war.sceneserver.config;

/**
 * 技能结算“加成数组”类型（对齐 C++ `EEffectCaculateCate`）。
 * <p>
 * value 的单位为“千分比”（permille），即
 * - 加法：
 *
 *   \[ value += attr \times permille/1000 \]
 * - 乘法：
 *
 *   \[ multAdd += attr \times permille/1000 \]
 *   \[ value = value \times (1 + multAdd) \]
 */
public enum EffectCaculateCate {
    NONE(0),

    // 1-12 自身
    SELF_PHY_ATTACK(1), SELF_MAGIC_ATTACK(2), SELF_PHY_DEFENCE(3), SELF_MAGIC_DEFENCE(4), SELF_NOW_HP(
        5), SELF_MAX_HP(6), SELF_LOST_HP_PERCENT(
            7), SELF_NOW_MP(8), SELF_MAX_MP(9), SELF_LOST_MP_PERCENT(10), SELF_LEVEL(11), SELF_MOVE_SPEED(12),

    // 21-32 目标
    TAR_PHY_ATTACK(21), TAR_MAGIC_ATTACK(22), TAR_PHY_DEFENCE(23), TAR_MAGIC_DEFENCE(24), TAR_NOW_HP(
        25), TAR_MAX_HP(26), TAR_LOST_HP_PERCENT(
            27), TAR_NOW_MP(28), TAR_MAX_MP(29), TAR_LOST_MP_PERCENT(30), TAR_LEVEL(31), TAR_MOVE_SPEED(32);

    final int code;

    EffectCaculateCate(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    public static EffectCaculateCate fromCode(int code) {
        for (EffectCaculateCate c : values()) {
            if (c.code == code) {
                return c;
            }
        }
        return NONE;
    }
}
