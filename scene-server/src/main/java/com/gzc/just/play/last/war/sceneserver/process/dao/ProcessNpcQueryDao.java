package com.gzc.just.play.last.war.sceneserver.process.dao;

import java.util.List;
import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * NPC 跨族 pojo 访问的 dao 具名入口（pojo 由 dao 独占）。
 */
public final class ProcessNpcQueryDao implements ProcessDao {

    @Inject
    public ProcessNpcQueryDao() {
    }

    /** getBattleSession 的具名入口。 */
    public BattleCapabilityBundle getBattleSession(NPC pojo) {
        return pojo.getBattleSession();
    }

    /** getBelongAltar 的具名入口。 */
    public int getBelongAltar(NPC pojo) {
        return pojo.getBelongAltar();
    }

    /** getCamp 的具名入口。 */
    public GameObjectCamp getCamp(NPC pojo) {
        return pojo.getCamp();
    }

    /** getCurrentHealth 的具名入口。 */
    public int getCurrentHealth(NPC pojo) {
        return pojo.getCurrentHealth();
    }

    /** getHoldNpcObjectType 的具名入口。 */
    public int getHoldNpcObjectType(NPC pojo) {
        return pojo.getHoldNpcObjectType();
    }

    /** getHoldNpcOwnerGuid 的具名入口。 */
    public long getHoldNpcOwnerGuid(NPC pojo) {
        return pojo.getHoldNpcOwnerGuid();
    }

    /** getMaxHealth 的具名入口。 */
    public int getMaxHealth(NPC pojo) {
        return pojo.getMaxHealth();
    }

    /** getNpcName 的具名入口。 */
    public String getNpcName(NPC pojo) {
        return pojo.getNpcName();
    }

    /** getNpcTypeId 的具名入口。 */
    public int getNpcTypeId(NPC pojo) {
        return pojo.getNpcTypeId();
    }

    /** getObjectId 的具名入口。 */
    public long getObjectId(NPC pojo) {
        return pojo.getObjectId();
    }

    /** getOccupyPath 的具名入口。 */
    public List<Position> getOccupyPath(NPC pojo) {
        return pojo.getOccupyPath();
    }

    /** isDead 的具名入口。 */
    public boolean isDead(NPC pojo) {
        return pojo.isDead();
    }

    /** isHasAI 的具名入口。 */
    public boolean isHasAI(NPC pojo) {
        return pojo.isHasAI();
    }

    /** isHoldNpcHeadIconState 的具名入口。 */
    public boolean isHoldNpcHeadIconState(NPC pojo) {
        return pojo.isHoldNpcHeadIconState();
    }

    /** setHoldNpcHeadIconState 的具名入口。 */
    public void setHoldNpcHeadIconState(NPC pojo, boolean arg0) {
        pojo.setHoldNpcHeadIconState(arg0);
    }

    /** setHoldNpcObjectType 的具名入口。 */
    public void setHoldNpcObjectType(NPC pojo, int arg0) {
        pojo.setHoldNpcObjectType(arg0);
    }

    /** setHoldNpcOwnerGuid 的具名入口。 */
    public void setHoldNpcOwnerGuid(NPC pojo, long arg0) {
        pojo.setHoldNpcOwnerGuid(arg0);
    }

    /** setOccupyPath 的具名入口。 */
    public void setOccupyPath(NPC pojo, List<Position> arg0) {
        pojo.setOccupyPath(arg0);
    }

    /** setWmBornPos 的具名入口。 */
    public void setWmBornPos(NPC pojo, Position arg0) {
        pojo.setWmBornPos(arg0);
    }

    /** getObjectType 的具名入口。 */
    public GameObjectType getObjectType(NPC pojo) {
        return pojo.getObjectType();
    }
}
