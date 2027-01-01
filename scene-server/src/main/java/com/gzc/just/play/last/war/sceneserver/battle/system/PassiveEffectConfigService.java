package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.PassiveEffectConfigWriteDao;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveConsts;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;

/**
 * 被动效果配置的不变量约束服务。
 *
 * <p>{@link PassiveEffectConfig} 是纯数据载体，其千分比截断与非负约束按贫血化判据落在服务层。
 */
public final class PassiveEffectConfigService implements InBattleService, PassiveEffectConfigAccess {

    /** 被动效果配置 pojo 的具名更新入口，由编译期图注入。 */
    private final PassiveEffectConfigWriteDao passiveEffectConfigWriteDao;

    /** 由编译期图构造。 */
    @Inject
    public PassiveEffectConfigService(PassiveEffectConfigWriteDao passiveEffectConfigWriteDao) {
        this.passiveEffectConfigWriteDao = passiveEffectConfigWriteDao;
    }
    /**
     * 设置基础比例，截断到 0~1000。
     *
     * @param cfg 被动效果配置
     * @param value 原始值
     */
    public void setPercentPermille(PassiveEffectConfig cfg, int value) {
        passiveEffectConfigWriteDao.setPercentPermille(cfg, clampPermille(value));
    }

    /**
     * 设置目标最大生命比例，截断到 0~1000。
     *
     * @param cfg 被动效果配置
     * @param value 原始值
     */
    public void setTargetMaxHpPercentPermille(PassiveEffectConfig cfg, int value) {
        passiveEffectConfigWriteDao.setTargetMaxHpPercentPermille(cfg, clampPermille(value));
    }

    /**
     * 设置自身最大生命比例，截断到 0~1000。
     *
     * @param cfg 被动效果配置
     * @param value 原始值
     */
    public void setSelfMaxHpPercentPermille(PassiveEffectConfig cfg, int value) {
        passiveEffectConfigWriteDao.setSelfMaxHpPercentPermille(cfg, clampPermille(value));
    }

    /**
     * 设置等待时间，下限为 0。
     *
     * @param cfg 被动效果配置
     * @param value 原始值
     */
    public void setWaitMillis(PassiveEffectConfig cfg, int value) {
        passiveEffectConfigWriteDao.setWaitMillis(cfg, Math.max(0, value));
    }

    /**
     * 设置回生 HP 基数，下限为 0。
     *
     * @param cfg 被动效果配置
     * @param value 原始值
     */
    public void setHpBase(PassiveEffectConfig cfg, int value) {
        passiveEffectConfigWriteDao.setHpBase(cfg, Math.max(0, value));
    }

    /**
     * 设置回生 HP 比例，截断到 0~1000。
     *
     * @param cfg 被动效果配置
     * @param value 原始值
     */
    public void setHpPercentPermille(PassiveEffectConfig cfg, int value) {
        passiveEffectConfigWriteDao.setHpPercentPermille(cfg, clampPermille(value));
    }

    /**
     * 设置回生 MP 基数，下限为 0。
     *
     * @param cfg 被动效果配置
     * @param value 原始值
     */
    public void setMpBase(PassiveEffectConfig cfg, int value) {
        passiveEffectConfigWriteDao.setMpBase(cfg, Math.max(0, value));
    }

    /**
     * 设置回生 MP 比例，截断到 0~1000。
     *
     * @param cfg 被动效果配置
     * @param value 原始值
     */
    public void setMpPercentPermille(PassiveEffectConfig cfg, int value) {
        passiveEffectConfigWriteDao.setMpPercentPermille(cfg, clampPermille(value));
    }

    /** 千分比截断：小于 0 取 0，大于 1000 取 1000。 */
    private int clampPermille(int value) {
        if (value < 0) {
            return 0;
        }
        if (value > PassiveConsts.PERMILLE_MAX) {
            return PassiveConsts.PERMILLE_MAX;
        }
        return value;
    }
}
