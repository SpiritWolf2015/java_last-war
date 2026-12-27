package com.gzc.just.play.last.war.sceneserver.process.dao;

import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectType;

/**
 * PassiveEffectConfig 跨族 pojo 访问的 dao 具名入口（pojo 由 dao 独占）。
 */
public class ProcessPassiveEffectConfigQueryDao implements ProcessDao {

    @Inject
    public ProcessPassiveEffectConfigQueryDao() {
    }

    /** getEffectId 的具名入口。 */
    public static int getEffectId(PassiveEffectConfig pojo) {
        return pojo.getEffectId();
    }

    /** setBase 的具名入口。 */
    public static void setBase(PassiveEffectConfig pojo, int arg0) {
        pojo.setBase(arg0);
    }

    /** setEffectId 的具名入口。 */
    public static void setEffectId(PassiveEffectConfig pojo, int arg0) {
        pojo.setEffectId(arg0);
    }

    /** setType 的具名入口。 */
    public static void setType(PassiveEffectConfig pojo, PassiveEffectType arg0) {
        pojo.setType(arg0);
    }

}
