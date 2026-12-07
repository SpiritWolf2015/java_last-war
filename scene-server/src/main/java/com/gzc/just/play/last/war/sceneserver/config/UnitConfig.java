package com.gzc.just.play.last.war.sceneserver.config;

import java.util.ArrayList;
import java.util.List;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.ImpactGroup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.ImpactType;

/** UnitConfig（自 UnitConfigManager 拆分出的顶层类型）。 */
public final class UnitConfig {
    public double collisionRadius;

    /** 对齐 C++ `SNPCCfg::n32CollideRadius` 原始值（未除以 100），供 `IfInReleaseSkillRange` 距离加成使用。 */
    public int rawCollisionRadius;

    public ImpactType impactType;

    public ImpactGroup impactGroup;

    public long visibilityRange;

    // NPC 分类（对齐 C++ SNPCCfg）
    public int npcCate;

    public int npcCateChild;

    public int absorbConsumeCp;

    public int absorbSkillId;

    /** 对齐 C++ ChangeFPInAbsorb：吸附时的属性加成列表（n32AbsorbAttriChange + n32ConsumePer）。 */
    public List<AbsorbFpEntry> absorbFpEntries = new ArrayList<>();

    /** 对齐 C++ `GetEmitPos`：单位表现层发射偏移（`cEmitPos`）。 */
    public Vector3 emitPosOffset = new Vector3(0, 0, 0);

    /** 对齐 C++ `GetOnHitPos`：单位表现层命中偏移（`cOnHitPos`）。 */
    public Vector3 onHitPosOffset = new Vector3(0, 0, 0);

    // ==================== HeroCfg 扩展（机器人 AI：PrepareSkill/BuyItem） ====================

    // 对齐 C++ `SHeroCfg`：仅解析“机器人需要的子集”。
    // - heroSkillList：aun32SkillList[c_n32MaxHeroSkillNum]（C++ 为 7）
    // - buyItemList：aun32BuyItemList[32]
    public int[] heroSkillList;

    public int[] buyItemList;

    // 3.3：SHeroCfg / SNPCCfg 完整字段
    public int magicCate;

    public int attackWay;

    public int baseExp;

    public int expGrowth;

    public int[] baseFp = new int[20];

    public int[] growthFp = new int[20];

    public int cpRecover;

    public int[] heroPassiveSkillList;

    public int race;

    public int aiCate;

    public int aiTarId;

    public int pursueDist;

    public int guardDist;

    public int attMode;

    public int gotExp;

    public int killGotCp;

    public boolean canControl;

    public int campId;

    public int shopId;

    public int wmGroupCate;

    public boolean locked;

    public int[] npcSkillList;

    public int[] npcPassiveSkillIds;

    /**
     * 对齐 C++ `SFightProperty::n32MoveSpeed`（`baseFp` 下标 4）。
     * <p>
     * C++ 侧由 `CSSGUParameterMgr::AddBaseGroup` 把它写进 `eEffectCate_MoveSpeed`
     * （`SSGUParameterMgr.cpp:46`），单位实际移动速度取自配置，而不是构造时的硬编码值。
     */
    public int getBaseMoveSpeed() {
        return fightPropertyAt(UnitCfgConsts.FP_INDEX_MOVE_SPEED);
    }

    /** 对齐 C++ `SFightProperty::n32MaxHP`（`baseFp` 下标 7，`SSGUParameterMgr.cpp:51`）。 */
    public int getBaseMaxHp() {
        return fightPropertyAt(UnitCfgConsts.FP_INDEX_MAX_HP);
    }

    /** 对齐 C++ `SFightProperty::n32MaxMP`（`baseFp` 下标 8，`SSGUParameterMgr.cpp:52`）。 */
    public int getBaseMaxMp() {
        return fightPropertyAt(UnitCfgConsts.FP_INDEX_MAX_MP);
    }

    /**
     * 对齐 C++ SFightProperty::n32AttackDist（baseFp 下标 6，SSGUParameterMgr.cpp:64
     * 把它写进 eEffectCAte_AttackDist）。普攻与索敌的距离判定以它为准。
     */
    public int getBaseAttackDist() {
        return fightPropertyAt(UnitCfgConsts.FP_INDEX_ATTACK_DIST);
    }

    /**
     * 对齐 C++ SFightProperty::n32ReliveSecond（baseFp 下标 11，SSGUParameterMgr.cpp:55
     * 把它写进 eEffectCate_ReliveTime）。该值在 C++ 里按毫秒参与比较，见 CSSHero::CheckDeadState。
     */
    public int getBaseReliveSecond() {
        return fightPropertyAt(UnitCfgConsts.FP_INDEX_RELIVE_SECOND);
    }

    int fightPropertyAt(int index) {
        return (baseFp != null && index >= 0 && index < baseFp.length) ? baseFp[index] : 0;
    }

    public UnitConfig() {
    }

    public UnitConfig(double collisionRadius, ImpactType impactType, ImpactGroup impactGroup,
        long visibilityRange) {
        this.collisionRadius = collisionRadius;
        this.impactType = impactType;
        this.impactGroup = impactGroup;
        this.visibilityRange = visibilityRange;
    }
}
