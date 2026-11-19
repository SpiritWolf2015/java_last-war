package com.gzc.just.play.last.war.sceneserver.passive.effect;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;

/**
 * 被动效果配置的不变量约束服务。
 *
 * <p>{@link PassiveEffectConfig} 是纯数据载体，其千分比截断与非负约束按贫血化判据落在服务层。
 */
public final class PassiveEffectConfigService implements InBattleService {

    private static final int PERMILLE_MAX = 1000;

    private PassiveEffectConfigService() {
    }

    /**
     * 设置基础比例，截断到 0~1000。
     *
     * @param cfg 被动效果配置
     * @param value 原始值
     */
    public static void setPercentPermille(PassiveEffectConfig cfg, int value) {
        cfg.setPercentPermille(clampPermille(value));
    }

    /**
     * 设置目标最大生命比例，截断到 0~1000。
     *
     * @param cfg 被动效果配置
     * @param value 原始值
     */
    public static void setTargetMaxHpPercentPermille(PassiveEffectConfig cfg, int value) {
        cfg.setTargetMaxHpPercentPermille(clampPermille(value));
    }

    /**
     * 设置自身最大生命比例，截断到 0~1000。
     *
     * @param cfg 被动效果配置
     * @param value 原始值
     */
    public static void setSelfMaxHpPercentPermille(PassiveEffectConfig cfg, int value) {
        cfg.setSelfMaxHpPercentPermille(clampPermille(value));
    }

    /**
     * 设置等待时间，下限为 0。
     *
     * @param cfg 被动效果配置
     * @param value 原始值
     */
    public static void setWaitMillis(PassiveEffectConfig cfg, int value) {
        cfg.setWaitMillis(Math.max(0, value));
    }

    /**
     * 设置回生 HP 基数，下限为 0。
     *
     * @param cfg 被动效果配置
     * @param value 原始值
     */
    public static void setHpBase(PassiveEffectConfig cfg, int value) {
        cfg.setHpBase(Math.max(0, value));
    }

    /**
     * 设置回生 HP 比例，截断到 0~1000。
     *
     * @param cfg 被动效果配置
     * @param value 原始值
     */
    public static void setHpPercentPermille(PassiveEffectConfig cfg, int value) {
        cfg.setHpPercentPermille(clampPermille(value));
    }

    /**
     * 设置回生 MP 基数，下限为 0。
     *
     * @param cfg 被动效果配置
     * @param value 原始值
     */
    public static void setMpBase(PassiveEffectConfig cfg, int value) {
        cfg.setMpBase(Math.max(0, value));
    }

    /**
     * 设置回生 MP 比例，截断到 0~1000。
     *
     * @param cfg 被动效果配置
     * @param value 原始值
     */
    public static void setMpPercentPermille(PassiveEffectConfig cfg, int value) {
        cfg.setMpPercentPermille(clampPermille(value));
    }

    /** 千分比截断：小于 0 取 0，大于 1000 取 1000。 */
    private static int clampPermille(int value) {
        if (value < 0) {
            return 0;
        }
        if (value > PERMILLE_MAX) {
            return PERMILLE_MAX;
        }
        return value;
    }
}
