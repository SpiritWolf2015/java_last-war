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

    /** getDamageType 的具名入口。 */
    public DamageType getDamageType(DamageResult pojo) {
        return pojo.getDamageType();
    }

    /** getFinalDamage 的具名入口。 */
    public int getFinalDamage(DamageResult pojo) {
        return pojo.getFinalDamage();
    }

    /** isDodged 的具名入口。 */
    public boolean isDodged(DamageResult pojo) {
        return pojo.isDodged();
    }

    /** setCritical 的具名入口。 */
    public void setCritical(DamageResult pojo, boolean arg0) {
        pojo.setCritical(arg0);
    }

    /** setDamageReason 的具名入口。 */
    public void setDamageReason(DamageResult pojo, String arg0) {
        pojo.setDamageReason(arg0);
    }

    /** setDamageType 的具名入口。 */
    public void setDamageType(DamageResult pojo, DamageType arg0) {
        pojo.setDamageType(arg0);
    }

    /** setDodged 的具名入口。 */
    public void setDodged(DamageResult pojo, boolean arg0) {
        pojo.setDodged(arg0);
    }

    /** setFinalDamage 的具名入口。 */
    public void setFinalDamage(DamageResult pojo, int arg0) {
        pojo.setFinalDamage(arg0);
    }
}
