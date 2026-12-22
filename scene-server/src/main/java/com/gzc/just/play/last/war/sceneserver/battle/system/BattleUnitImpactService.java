package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.ImpactGroup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.ImpactType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.UnitConsts;

/**
 * 单位动态碰撞规则服务：无状态，按单位自身的对象类型与配置覆盖字段判定碰撞类型、碰撞组与碰撞关系。
 *
 * <p>承接自 GameUnit 的四个同名方法，逻辑逐句迁移；C++ 对齐注释随迁移保留。
 * 判定均为静态纯函数，不依赖战斗上下文，调用方无需持有本场 service 实例；
 * 这样以 mock 单位作参数的既有测试不必为能力入口补桩。
 */
@BattleScope
public class BattleUnitImpactService implements InBattleService {
    @Inject
    public BattleUnitImpactService() {
    }
    /**
     * 默认碰撞类型：
     *
     * - BUILDING：全碰撞（对齐 C++ 建筑 `SSMoveObjectImpactType_ALL`）
     * - 其他：组碰撞
     */
    public static ImpactType getImpactType(GameUnit unit) {
        ImpactType override = unit.getImpactTypeOverride();
        if (override != null) {
            return override;
        }
        GameObjectType t = unit.getObjectType();
        if (t == GameObjectType.BUILDING) {
            return ImpactType.ALL;
        }
        return ImpactType.GROUP;
    }

    /**
     * 默认碰撞组：按对象类型映射（对齐 C++ `GetDefalutImpactGruopID` 的主干）。
     */
    /**
     * 默认碰撞组的静态纯函数实现，供值对象等无需本场 service 实例的调用方复用。
     *
     * @param unit 目标单位
     * @return 默认碰撞组
     */
    public static ImpactGroup impactGroupOf(GameUnit unit) {
        ImpactGroup g = unit.getImpactGroupOverride();

        if (g == null) {
            GameObjectType t = unit.getObjectType();
            if (t == GameObjectType.HERO) {
                g = ImpactGroup.HERO;
            } else if (t == GameObjectType.SOLDIER) {
                g = ImpactGroup.SOLDIER;
            } else if (t == GameObjectType.MONSTER) {
                g = ImpactGroup.WILD;
            } else if (t == GameObjectType.BUILDING) {
                g = ImpactGroup.ALL;
            } else if (t == GameObjectType.NPC) {
                // 当前 Java 侧尚未细分 NPC 子类，先按士兵组近似。
                g = ImpactGroup.SOLDIER;
            } else {
                g = ImpactGroup.NONE;
            }
        }

        // 对齐 C++ SSNPC::GetDefalutImpactGruopID：
        // - 野怪（WideAnimal）若 belongAltar>0，则“祭坛兵”碰撞组按 SOLDIER 处理。
        // 说明：impactGroupOverride 通常来自 NPCCfg（npcCate=WideAnimal => WILD），这里在其基础上做运行时覆盖。
        if (unit instanceof NPC npc && npc.getBelongAltar() > 0) {
            if (g == ImpactGroup.WILD) {
                return ImpactGroup.SOLDIER;
            }
        }

        return g;
    }

    public static ImpactGroup getImpactGroupId(GameUnit unit) {
        return impactGroupOf(unit);
    }
    /**
     * 对齐 C++ `IfPosImpact`：碰撞规则（Group/All/NoImpact）。
     * <p>
     * 说明：
     * - mover=GROUP：仅与“同组 + ALL组(建筑等)”碰撞
     * - mover=ALL：与所有可碰撞体碰撞
     * - mover=NO_IMPACT：不与任何对象碰撞
     */
    public static boolean canCollideWith(GameUnit mover, GameUnit obstacle) {
        if (obstacle == null) {
            return false;
        }

        ImpactType moverType = getImpactType(mover);
        if (moverType == ImpactType.NO_IMPACT) {
            return false;
        }
        if (getImpactType(obstacle) == ImpactType.NO_IMPACT) {
            return false;
        }

        if (moverType == ImpactType.GROUP) {
            ImpactGroup mg = getImpactGroupId(mover);
            ImpactGroup og = getImpactGroupId(obstacle);
            return og == mg || og == ImpactGroup.ALL;
        }

        // mover=ALL
        return true;
    }

    /**
     * 对齐 C++ `IfCanImpact`：是否参与动态碰撞。
     */
    public static boolean ifCanImpact(GameUnit unit) {
        return unit.isActive()
            && !unit.isDestroyed()
            && !unit.isDead()
            && (!Double.isNaN(unit.getCollisionRadiusOverride())
                ? unit.getCollisionRadiusOverride() : UnitConsts.DEFAULT_UNIT_RADIUS) > 0
            && getImpactType(unit) != ImpactType.NO_IMPACT;
    }
}
