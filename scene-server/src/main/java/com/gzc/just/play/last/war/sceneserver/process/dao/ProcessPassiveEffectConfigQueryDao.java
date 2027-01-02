package com.gzc.just.play.last.war.sceneserver.process.dao;

import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectType;

/**
 * PassiveEffectConfig 跨族 pojo 访问的 dao 具名入口（pojo 由 dao 独占）。
 */
public final class ProcessPassiveEffectConfigQueryDao implements ProcessDao {

    @Inject
    public ProcessPassiveEffectConfigQueryDao() {
    }

    /** queryEffectId 的具名入口。 */
    public int queryEffectId(PassiveEffectConfig pojo) {
        return pojo.getEffectId();
    }

    /** updateBase 的具名入口。 */
    public void updateBase(PassiveEffectConfig pojo, int arg0) {
        pojo.setBase(arg0);
    }

    /** updateEffectId 的具名入口。 */
    public void updateEffectId(PassiveEffectConfig pojo, int arg0) {
        pojo.setEffectId(arg0);
    }

    /** updateType 的具名入口。 */
    public void updateType(PassiveEffectConfig pojo, PassiveEffectType arg0) {
        pojo.setType(arg0);
    }

}
