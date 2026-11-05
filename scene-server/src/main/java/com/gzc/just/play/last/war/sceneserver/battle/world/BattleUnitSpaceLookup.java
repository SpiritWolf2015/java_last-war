package com.gzc.just.play.last.war.sceneserver.battle.world;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleMapNpcManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;

/**
 * 单位与空间能力：在单位表只读查询之外提供空间落点、注册与导航能力。
 */
public interface BattleUnitSpaceLookup extends BattleUnitLookup {

    Position resetPos(Position desired, long ignoreObjGuid, boolean checkStatic, boolean checkDynamic,
        int maxRadiusCells);

    Position resetPos(Position desired, long ignoreObjGuid, boolean checkStatic, boolean checkDynamic);

    double[] resetPosByPath(long moverObjGuid, double startX, double startZ, double endX, double endZ,
        boolean checkStatic, boolean checkDynamic);

    Position getFirstFreePosByPath(Position start, Position end, long ignoreObjGuid, boolean checkStatic,
        boolean checkDynamic);

    boolean registerUnit(GameUnit unit);

    boolean checkObjCanBeHurt(GameUnit beHurtObj, GameUnit atkObj);

    GameUnit resolveMasterAsHeroForEffects(GameUnit master);

    void updateHeroPos(long heroObjGuid, int x, int z, int angle);

    BattleMapNpcManager getMapNpcManager();

    GridNavMap getNavMap();

    void setNavMap(GridNavMap navMap);

    long nextStaticNpcObjGuid(int objIdx);
}
