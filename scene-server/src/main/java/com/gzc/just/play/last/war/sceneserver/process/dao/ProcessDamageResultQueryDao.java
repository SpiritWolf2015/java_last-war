package com.gzc.just.play.last.war.sceneserver.process.dao;

import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.damage.DamageResult;
import com.gzc.just.play.last.war.sceneserver.damage.DamageType;

/**
 * DamageResult 跨族 pojo 访问的 dao 具名入口（pojo 由 dao 独占）。
 */
public final class ProcessDamageResultQueryDao implements ProcessDao {

    @Inject
    public ProcessDamageResultQueryDao() {
    }

    /** queryDamageType 的具名入口。 */
    public DamageType queryDamageType(DamageResult pojo) {
        return pojo.getDamageType();
    }

    /** queryFinalDamage 的具名入口。 */
    public int queryFinalDamage(DamageResult pojo) {
        return pojo.getFinalDamage();
    }

    /** queryDodged 的具名入口。 */
    public boolean queryDodged(DamageResult pojo) {
        return pojo.isDodged();
    }

    /** updateCritical 的具名入口。 */
    public void updateCritical(DamageResult pojo, boolean arg0) {
        pojo.setCritical(arg0);
    }

    /** updateDamageReason 的具名入口。 */
    public void updateDamageReason(DamageResult pojo, String arg0) {
        pojo.setDamageReason(arg0);
    }

    /** updateDamageType 的具名入口。 */
    public void updateDamageType(DamageResult pojo, DamageType arg0) {
        pojo.setDamageType(arg0);
    }

    /** updateDodged 的具名入口。 */
    public void updateDodged(DamageResult pojo, boolean arg0) {
        pojo.setDodged(arg0);
    }

    /** updateFinalDamage 的具名入口。 */
    public void updateFinalDamage(DamageResult pojo, int arg0) {
        pojo.setFinalDamage(arg0);
    }
}
