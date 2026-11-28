package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.HashSet;
import java.util.Set;
import java.util.function.BiPredicate;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.space.BattleUnitImpactUtils;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitUtils;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.ImpactGroup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 引导/关卡战斗的事件侧受击规则（脚本化分支最小落点）。
 * <p>
 * 对齐 C++ `CSSGuideBattle::CheckObjCanBeHurt` 的核心语义：
 * - 可按事件阶段控制“指定建筑是否可受击”；
 * - 可按事件阶段控制“指定玩家英雄无敌（不可被改血）”；
 * - 支持按 `npcTypeId + objType + atkType` 做建筑可受击的细粒度约束。
 */
public class GuideBattleEventRule implements InBattleService, BiPredicate<GameUnit, GameUnit> {

    /** 当前允许受击的建筑对象（objGuid）。 */
    private final Set<Long> hurtableBuildingGuids = new HashSet<>();

    /** 当前处于“无敌”状态的英雄对象（objGuid）。 */
    private final Set<Long> invincibleHeroGuids = new HashSet<>();

    /** 对齐 C++ EGuideHurtObjType。 */
    private static final int GUIDE_HURT_OBJ_ARROW = 1;

    private static final int GUIDE_HURT_OBJ_ALTAR = 2;

    private static final int GUIDE_HURT_OBJ_BASE = 3;

    /** 对齐 C++ EGuideAtkType。 */
    private static final int GUIDE_ATK_TYPE_SOLDIER = 1;

    private static final int GUIDE_ATK_TYPE_USER = 2;

    private static final int GUIDE_ATK_TYPE_ALL = 3;

    /** 当前允许受击的建筑类型约束（npcTypeId + objType + atkType）。 */
    private final Set<BuildingHurtConstraint> hurtableBuildingConstraints = new HashSet<>();

    /** 阶段事件：允许某个建筑受击。 */
    public void allowBuildingBeHurt(long buildingGuid) {
        if (buildingGuid > 0) {
            hurtableBuildingGuids.add(buildingGuid);
        }
    }

    /** 阶段事件：禁止某个建筑受击。 */
    public void disallowBuildingBeHurt(long buildingGuid) {
        if (buildingGuid > 0) {
            hurtableBuildingGuids.remove(buildingGuid);
        }
    }

    /** 阶段事件：设置英雄是否无敌。 */
    public void setHeroInvincible(long heroGuid, boolean invincible) {
        if (heroGuid <= 0) {
            return;
        }
        if (invincible) {
            invincibleHeroGuids.add(heroGuid);
        } else {
            invincibleHeroGuids.remove(heroGuid);
        }
    }

    /** 长尾规则：英雄死亡时清理无敌态（对齐 C++ DelHeroNoHurtStateAtDead）。 */
    public void onHeroDead(long heroGuid) {
        if (heroGuid > 0) {
            invincibleHeroGuids.remove(heroGuid);
        }
    }

    /** 阶段事件：允许某个建筑类型受击（兼容旧调用，默认放开全部攻击者）。 */
    public void allowBuildingTypeBeHurt(int npcTypeId) {
        allowBuildingTypeBeHurt(npcTypeId, 0, GUIDE_ATK_TYPE_ALL);
    }

    /** 阶段事件：按配置维度放开建筑受击（npcTypeId + objType + atkType）。 */
    public void allowBuildingTypeBeHurt(int npcTypeId, int objType, int atkType) {
        if (npcTypeId > 0) {
            hurtableBuildingConstraints.add(new BuildingHurtConstraint(npcTypeId, objType, atkType));
        }
    }

    /** 阶段事件：禁止某个建筑类型受击（npcTypeId）。 */
    public void disallowBuildingTypeBeHurt(int npcTypeId) {
        if (npcTypeId <= 0) {
            return;
        }
        java.util.Iterator<BuildingHurtConstraint> iterator = hurtableBuildingConstraints.iterator();
        while (iterator.hasNext()) {
            if (iterator.next().npcTypeId() == npcTypeId) {
                iterator.remove();
            }
        }
    }

    @Override
    public boolean test(GameUnit beHurtObj, GameUnit atkObj) {
        if (beHurtObj == null || beHurtObj.isDead()) {
            return true;
        }

        if (GameUnitUtils.isHero(beHurtObj) && invincibleHeroGuids.contains(beHurtObj.getObjectId())) {
            return false;
        }

        if (isBuildingLike(beHurtObj)) {
            if (atkObj != null && isBuildingLike(atkObj)) {
                return true;
            }
            if (hurtableBuildingGuids.contains(beHurtObj.getObjectId())) {
                return true;
            }
            if (beHurtObj instanceof NPC npc) {
                return canBuildingBeHurtByConstraint(npc, atkObj);
            }
            return false;
        }

        return true;
    }

    private boolean canBuildingBeHurtByConstraint(NPC beHurtNpc, GameUnit atkObj) {
        for (BuildingHurtConstraint c : hurtableBuildingConstraints) {
            if (c.npcTypeId() != beHurtNpc.getNpcTypeId()) {
                continue;
            }
            if (!matchesObjType(beHurtNpc, c.objType())) {
                continue;
            }
            if (!matchesAtkType(atkObj, c.atkType())) {
                continue;
            }
            return true;
        }
        return false;
    }

    private boolean matchesAtkType(GameUnit atkObj, int atkType) {
        var switchKey = atkType;
        if (switchKey == GUIDE_ATK_TYPE_SOLDIER) {
            return atkObj instanceof NPC && !isBuildingLike(atkObj);
        } else if (switchKey == GUIDE_ATK_TYPE_USER) {
            return atkObj != null && GameUnitUtils.isHero(atkObj);
        } else if (switchKey == GUIDE_ATK_TYPE_ALL || switchKey == 0) {
            return true;
        }
        return false;
    }

    /**
     * 取 NPC 类型配置。unitConfig 是进程级单例（Spring bean），经 BattleConfigLookup 持有；
     * 未挂载 session 时返回 null，调用方按“无配置”处理。
     */
    private UnitConfig npcTypeConfigOf(NPC npc) {
        if (npc == null) {
            return null;
        }
        BattleConfigLookup session = GameUnitUtils.getSession(npc);
        if (session == null || session.getUnitConfig() == null) {
            return null;
        }
        return session.getUnitConfig().getNpcConfigByTypeId(npc.getNpcTypeId());
    }

    private boolean matchesObjType(NPC beHurtNpc, int objType) {
        if (objType <= 0) {
            return true;
        }

        UnitConfig cfg = npcTypeConfigOf(beHurtNpc);
        if (cfg == null) {
            return true;
        }

        var switchKey = objType;
        if (switchKey == GUIDE_HURT_OBJ_ALTAR) {
            return cfg.npcCateChild == UnitConfigManager.NPC_CATE_CHILD_ALTAR;
        } else if (switchKey == GUIDE_HURT_OBJ_BASE) {
            return cfg.npcCateChild == UnitConfigManager.NPC_CATE_CHILD_BASE;
        } else if (switchKey == GUIDE_HURT_OBJ_ARROW) {
            return cfg.npcCateChild != UnitConfigManager.NPC_CATE_CHILD_ALTAR
                && cfg.npcCateChild != UnitConfigManager.NPC_CATE_CHILD_BASE;
        }
        return true;
    }

    private boolean isBuildingLike(GameUnit unit) {
        if (unit == null) {
            return false;
        }
        if (unit.getObjectType() == GameObjectType.BUILDING) {
            return true;
        }
        return BattleUnitImpactUtils.getImpactGroupId(unit) == ImpactGroup.ALL;
    }
}
