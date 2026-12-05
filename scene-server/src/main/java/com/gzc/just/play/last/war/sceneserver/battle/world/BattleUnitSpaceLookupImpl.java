package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Collection;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleMapNpcManager;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.effect.StatusEffectManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;

/**
 * 单位与空间落点能力承载者。
 *
 * <p>早构造、只依赖战斗根对象；运行期把能力方法委托回根对象，供单位对象图按能力域注入。
 */
public class BattleUnitSpaceLookupImpl implements BattleUnitSpaceLookup, InBattleService {

    private final BattleSession session;

    public BattleUnitSpaceLookupImpl(BattleSession session) {
        this.session = session;
    }

    @Override
    public Position resetPos(Position desired,
        long ignoreObjGuid,
        boolean checkStatic,
        boolean checkDynamic,
        int maxRadiusCells) {
        return session.getPartialGateway().resetPos(desired, ignoreObjGuid, checkStatic, checkDynamic, maxRadiusCells);
    }

    @Override
    public Position resetPos(Position desired, long ignoreObjGuid, boolean checkStatic, boolean checkDynamic) {
        return session.getPartialGateway().resetPos(desired, ignoreObjGuid, checkStatic, checkDynamic);
    }

    @Override
    public double[] resetPosByPath(long moverObjGuid,
        double startX,
        double startZ,
        double endX,
        double endZ,
        boolean checkStatic,
        boolean checkDynamic) {
        return session.getPartialGateway().resetPosByPath(moverObjGuid, startX, startZ, endX, endZ, checkStatic,
            checkDynamic);
    }

    @Override
    public Position getFirstFreePosByPath(Position start,
        Position end,
        long ignoreObjGuid,
        boolean checkStatic,
        boolean checkDynamic) {
        return session.getPartialGateway().getFirstFreePosByPath(start, end, ignoreObjGuid, checkStatic, checkDynamic);
    }

    @Override
    public boolean registerUnit(GameUnit unit) {
        return session.getCapabilityBundle().registerUnit(unit);
    }

    @Override
    public boolean checkObjCanBeHurt(GameUnit beHurtObj, GameUnit atkObj) {
        return session.getPartialGateway().checkObjCanBeHurt(beHurtObj, atkObj);
    }

    @Override
    public GameUnit resolveMasterAsHeroForEffects(GameUnit master) {
        return session.getPartialGateway().resolveMasterAsHeroForEffects(master);
    }

    @Override
    public void updateHeroPos(long heroObjGuid, int x, int z, int angle) {
        session.getCapabilityBundle().updateHeroPos(heroObjGuid, x, z, angle);
    }

    @Override
    public BattleMapNpcManager getMapNpcManager() {
        return session.getMapNpcManager();
    }

    @Override
    public GridNavMap getNavMap() {
        return session.getNavMap();
    }

    @Override
    public void setNavMap(GridNavMap navMap) {
        session.setNavMap(navMap);
    }

    @Override
    public long nextStaticNpcObjGuid(int objIdx) {
        return session.getPartialGateway().nextStaticNpcObjGuid(objIdx);
    }

    @Override
    public GameUnit getUnit(long objGuid) {
        return session.getLookupGateway().getUnit(objGuid);
    }

    @Override
    public Collection<GameUnit> getAllUnits() {
        return session.getLookupGateway().getAllUnits();
    }

    @Override
    public SkillManager getSkillManager(long objGuid) {
        return session.getLookupGateway().getSkillManager(objGuid);
    }

    @Override
    public StatusEffectManager getStatusEffectManager(long objGuid) {
        return session.getLookupGateway().getStatusEffectManager(objGuid);
    }
}
