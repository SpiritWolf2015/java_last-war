package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.PassiveEffectConfigWriteDao;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveConsts;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;

/**
 * 被动效果配置的不变量约束服务。
 *
 * <p>{@link PassiveEffectConfig} 是纯数据载体，其千分比截断与非负约束按贫血化判据落在服务层。
 */
public class PassiveEffectConfigService implements InBattleService {
    /**
     * 设置基础比例，截断到 0~1000。
     *
     * @param cfg 被动效果配置
     * @param value 原始值
     */
    public static void setPercentPermille(PassiveEffectConfig cfg, int value) {
        PassiveEffectConfigWriteDao.setPercentPermille(cfg, clampPermille(value));
    }

    /**
     * 设置目标最大生命比例，截断到 0~1000。
     *
     * @param cfg 被动效果配置
     * @param value 原始值
     */
    public static void setTargetMaxHpPercentPermille(PassiveEffectConfig cfg, int value) {
        PassiveEffectConfigWriteDao.setTargetMaxHpPercentPermille(cfg, clampPermille(value));
    }

    /**
     * 设置自身最大生命比例，截断到 0~1000。
     *
     * @param cfg 被动效果配置
     * @param value 原始值
     */
    public static void setSelfMaxHpPercentPermille(PassiveEffectConfig cfg, int value) {
        PassiveEffectConfigWriteDao.setSelfMaxHpPercentPermille(cfg, clampPermille(value));
    }

    /**
     * 设置等待时间，下限为 0。
     *
     * @param cfg 被动效果配置
     * @param value 原始值
     */
    public static void setWaitMillis(PassiveEffectConfig cfg, int value) {
        PassiveEffectConfigWriteDao.setWaitMillis(cfg, Math.max(0, value));
    }

    /**
     * 设置回生 HP 基数，下限为 0。
     *
     * @param cfg 被动效果配置
     * @param value 原始值
     */
    public static void setHpBase(PassiveEffectConfig cfg, int value) {
        PassiveEffectConfigWriteDao.setHpBase(cfg, Math.max(0, value));
    }

    /**
     * 设置回生 HP 比例，截断到 0~1000。
     *
     * @param cfg 被动效果配置
     * @param value 原始值
     */
    public static void setHpPercentPermille(PassiveEffectConfig cfg, int value) {
        PassiveEffectConfigWriteDao.setHpPercentPermille(cfg, clampPermille(value));
    }

    /**
     * 设置回生 MP 基数，下限为 0。
     *
     * @param cfg 被动效果配置
     * @param value 原始值
     */
    public static void setMpBase(PassiveEffectConfig cfg, int value) {
        PassiveEffectConfigWriteDao.setMpBase(cfg, Math.max(0, value));
    }

    /**
     * 设置回生 MP 比例，截断到 0~1000。
     *
     * @param cfg 被动效果配置
     * @param value 原始值
     */
    public static void setMpPercentPermille(PassiveEffectConfig cfg, int value) {
        PassiveEffectConfigWriteDao.setMpPercentPermille(cfg, clampPermille(value));
    }

    /** 千分比截断：小于 0 取 0，大于 1000 取 1000。 */
    private static int clampPermille(int value) {
        if (value < 0) {
            return 0;
        }
        if (value > PassiveConsts.PERMILLE_MAX) {
            return PassiveConsts.PERMILLE_MAX;
        }
        return value;
    }
}
