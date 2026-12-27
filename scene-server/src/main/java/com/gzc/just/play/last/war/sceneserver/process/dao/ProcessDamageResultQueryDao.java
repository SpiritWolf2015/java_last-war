package com.gzc.just.play.last.war.sceneserver.process.dao;

import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.damage.DamageResult;
import com.gzc.just.play.last.war.sceneserver.damage.DamageType;

/**
 * DamageResult 跨族 pojo 访问的 dao 具名入口（pojo 由 dao 独占）。
 */
public class ProcessDamageResultQueryDao implements ProcessDao {

    @Inject
    public ProcessDamageResultQueryDao() {
    }

    /** getDamageType 的具名入口。 */
    public static DamageType getDamageType(DamageResult pojo) {
        return pojo.getDamageType();
    }

    /** getFinalDamage 的具名入口。 */
    public static int getFinalDamage(DamageResult pojo) {
        return pojo.getFinalDamage();
    }

    /** isDodged 的具名入口。 */
    public static boolean isDodged(DamageResult pojo) {
        return pojo.isDodged();
    }
}
