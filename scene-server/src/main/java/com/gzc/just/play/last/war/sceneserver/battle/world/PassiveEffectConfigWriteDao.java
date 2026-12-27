package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;

/**
 * PassiveEffectConfig 状态具名更新入口（dao 独占 pojo 所有权）。
 */
@BattleScope
public class PassiveEffectConfigWriteDao implements InBattleDao {

    @Inject
    public PassiveEffectConfigWriteDao() {
    }

    /** setPercentPermille 的具名更新入口。 */
    public static void setPercentPermille(PassiveEffectConfig pojo, int value) {
        pojo.setPercentPermille(value);
    }

    /** setTargetMaxHpPercentPermille 的具名更新入口。 */
    public static void setTargetMaxHpPercentPermille(PassiveEffectConfig pojo, int value) {
        pojo.setTargetMaxHpPercentPermille(value);
    }

    /** setSelfMaxHpPercentPermille 的具名更新入口。 */
    public static void setSelfMaxHpPercentPermille(PassiveEffectConfig pojo, int value) {
        pojo.setSelfMaxHpPercentPermille(value);
    }

    /** setWaitMillis 的具名更新入口。 */
    public static void setWaitMillis(PassiveEffectConfig pojo, int value) {
        pojo.setWaitMillis(value);
    }

    /** setHpBase 的具名更新入口。 */
    public static void setHpBase(PassiveEffectConfig pojo, int value) {
        pojo.setHpBase(value);
    }

    /** setHpPercentPermille 的具名更新入口。 */
    public static void setHpPercentPermille(PassiveEffectConfig pojo, int value) {
        pojo.setHpPercentPermille(value);
    }

    /** setMpBase 的具名更新入口。 */
    public static void setMpBase(PassiveEffectConfig pojo, int value) {
        pojo.setMpBase(value);
    }

    /** setMpPercentPermille 的具名更新入口。 */
    public static void setMpPercentPermille(PassiveEffectConfig pojo, int value) {
        pojo.setMpPercentPermille(value);
    }

}
