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

    /** queryBattleSession 的具名入口。 */
    public BattleCapabilityBundle queryBattleSession(NPC pojo) {
        return pojo.getBattleSession();
    }

    /** queryBelongAltar 的具名入口。 */
    public int queryBelongAltar(NPC pojo) {
        return pojo.getBelongAltar();
    }

    /** queryCamp 的具名入口。 */
    public GameObjectCamp queryCamp(NPC pojo) {
        return pojo.getCamp();
    }

    /** queryCurrentHealth 的具名入口。 */
    public int queryCurrentHealth(NPC pojo) {
        return pojo.getCurrentHealth();
    }

    /** queryHoldNpcObjectType 的具名入口。 */
    public int queryHoldNpcObjectType(NPC pojo) {
        return pojo.getHoldNpcObjectType();
    }

    /** queryHoldNpcOwnerGuid 的具名入口。 */
    public long queryHoldNpcOwnerGuid(NPC pojo) {
        return pojo.getHoldNpcOwnerGuid();
    }

    /** queryMaxHealth 的具名入口。 */
    public int queryMaxHealth(NPC pojo) {
        return pojo.getMaxHealth();
    }

    /** queryNpcName 的具名入口。 */
    public String queryNpcName(NPC pojo) {
        return pojo.getNpcName();
    }

    /** queryNpcTypeId 的具名入口。 */
    public int queryNpcTypeId(NPC pojo) {
        return pojo.getNpcTypeId();
    }

    /** queryObjectId 的具名入口。 */
    public long queryObjectId(NPC pojo) {
        return pojo.getObjectId();
    }

    /** queryOccupyPath 的具名入口。 */
    public List<Position> queryOccupyPath(NPC pojo) {
        return pojo.getOccupyPath();
    }

    /** queryDead 的具名入口。 */
    public boolean queryDead(NPC pojo) {
        return pojo.isDead();
    }

    /** queryHasAI 的具名入口。 */
    public boolean queryHasAI(NPC pojo) {
        return pojo.isHasAI();
    }

    /** queryHoldNpcHeadIconState 的具名入口。 */
    public boolean queryHoldNpcHeadIconState(NPC pojo) {
        return pojo.isHoldNpcHeadIconState();
    }

    /** updateHoldNpcHeadIconState 的具名入口。 */
    public void updateHoldNpcHeadIconState(NPC pojo, boolean arg0) {
        pojo.setHoldNpcHeadIconState(arg0);
    }

    /** updateHoldNpcObjectType 的具名入口。 */
    public void updateHoldNpcObjectType(NPC pojo, int arg0) {
        pojo.setHoldNpcObjectType(arg0);
    }

    /** updateHoldNpcOwnerGuid 的具名入口。 */
    public void updateHoldNpcOwnerGuid(NPC pojo, long arg0) {
        pojo.setHoldNpcOwnerGuid(arg0);
    }

    /** updateOccupyPath 的具名入口。 */
    public void updateOccupyPath(NPC pojo, List<Position> arg0) {
        pojo.setOccupyPath(arg0);
    }

    /** updateWmBornPos 的具名入口。 */
    public void updateWmBornPos(NPC pojo, Position arg0) {
        pojo.setWmBornPos(arg0);
    }

    /** queryObjectType 的具名入口。 */
    public GameObjectType queryObjectType(NPC pojo) {
        return pojo.getObjectType();
    }
}
