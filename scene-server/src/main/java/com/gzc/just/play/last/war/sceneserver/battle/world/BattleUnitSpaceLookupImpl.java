package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Collection;
import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleMapNpcManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMapFactory;
import com.gzc.just.play.last.war.sceneserver.process.UnitSkillManagerAccess;
import com.gzc.just.play.last.war.sceneserver.process.UnitStatusEffectAccess;

/**
 * 单位与空间落点能力承载者。
 *
 * <p>早构造、不依赖战斗根对象；装配末尾由 BattleAssembler 一次性 bind 实际承载者，供单位对象图按能力域注入。
 */
@BattleScope
public class BattleUnitSpaceLookupImpl implements BattleUnitSpaceLookup, InBattleService {
    /** 默认导航网格，与根对象原有默认值同源。 */
    private final GridNavMap defaultNavMap;

    /** 由图构造，经发布后只读的工厂创建默认网格。 */
    @Inject
    public BattleUnitSpaceLookupImpl(GridNavMapFactory gridNavMapFactory) {
        this.defaultNavMap = gridNavMapFactory.createDefaultBattleMap();
    }

    /** 部分能力承载者（无契约窄接口）。 */
    private BattleUnitSpacePartialAccess partialAccess;

    /** 单位只读查询窄接口。 */
    private BattleUnitLookup unitLookup;

    /** 战斗命令入口窄接口。 */
    private BattleCommandAccess commandAccess;

    /** 地图 NPC 管理器。 */
    private BattleMapNpcManager mapNpcManager;

    /** battle 使用的导航网格（按 mapId 绑定）。 */
    private GridNavMap navMap;

    /** 由 BattleAssembler 在全部承载者构造完成后一次性注入。 */
    public void bindDependencies(BattleUnitSpacePartialAccess partialAccess,
        BattleUnitLookup unitLookup, BattleCommandAccess commandAccess,
        BattleMapNpcManager mapNpcManager) {
        this.partialAccess = partialAccess;
        this.unitLookup = unitLookup;
        this.commandAccess = commandAccess;
        this.mapNpcManager = mapNpcManager;
    }

    /** 覆盖部分能力承载者；供后置装配与能力录制注入共用。 */
    public void bindPartialAccess(BattleUnitSpacePartialAccess partialAccess) {
        this.partialAccess = partialAccess;
    }

    @Override
    public Position resetPos(Position desired,
        long ignoreObjGuid,
        boolean checkStatic,
        boolean checkDynamic,
        int maxRadiusCells) {
        return partialAccess.resetPos(desired, ignoreObjGuid, checkStatic, checkDynamic, maxRadiusCells);
    }

    @Override
    public Position resetPos(Position desired, long ignoreObjGuid, boolean checkStatic, boolean checkDynamic) {
        return partialAccess.resetPos(desired, ignoreObjGuid, checkStatic, checkDynamic);
    }

    @Override
    public double[] resetPosByPath(long moverObjGuid,
        double startX,
        double startZ,
        double endX,
        double endZ,
        boolean checkStatic,
        boolean checkDynamic) {
        return partialAccess.resetPosByPath(moverObjGuid, startX, startZ, endX, endZ, checkStatic,
            checkDynamic);
    }

    @Override
    public Position getFirstFreePosByPath(Position start,
        Position end,
        long ignoreObjGuid,
        boolean checkStatic,
        boolean checkDynamic) {
        return partialAccess.getFirstFreePosByPath(start, end, ignoreObjGuid, checkStatic, checkDynamic);
    }

    @Override
    public boolean registerUnit(GameUnit unit) {
        return commandAccess.registerUnit(unit);
    }

    @Override
    public boolean checkObjCanBeHurt(GameUnit beHurtObj, GameUnit atkObj) {
        return partialAccess.checkObjCanBeHurt(beHurtObj, atkObj);
    }

    @Override
    public GameUnit resolveMasterAsHeroForEffects(GameUnit master) {
        return partialAccess.resolveMasterAsHeroForEffects(master);
    }

    @Override
    public void updateHeroPos(long heroObjGuid, int x, int z, int angle) {
        commandAccess.updateHeroPos(heroObjGuid, x, z, angle);
    }

    @Override
    public BattleMapNpcManager getMapNpcManager() {
        return mapNpcManager;
    }

    @Override
    public GridNavMap getNavMap() {
        return navMap != null ? navMap : defaultNavMap;
    }

    @Override
    public void setNavMap(GridNavMap navMap) {
        this.navMap = navMap;
    }

    @Override
    public long nextStaticNpcObjGuid(int objIdx) {
        return partialAccess.nextStaticNpcObjGuid(objIdx);
    }

    @Override
    public GameUnit getUnit(long objGuid) {
        return unitLookup.getUnit(objGuid);
    }

    @Override
    public Collection<GameUnit> getAllUnits() {
        return unitLookup.getAllUnits();
    }

    @Override
    public UnitSkillManagerAccess getSkillManager(long objGuid) {
        return unitLookup.getSkillManager(objGuid);
    }

    @Override
    public UnitStatusEffectAccess getStatusEffectManager(long objGuid) {
        return unitLookup.getStatusEffectManager(objGuid);
    }
}
