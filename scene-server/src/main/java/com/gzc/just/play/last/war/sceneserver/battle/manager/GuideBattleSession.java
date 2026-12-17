package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleGraphInitializer;

/**
 * 引导战斗 runtime。
 * <p>
 * 对齐 C++ `CSSGuideBattle : CSSBattle` 的子类语义：
 * - 仅由 `SceneBattleType.GUIDE1` 建战路径创建；
 * - 默认启用 guide 受击规则；
 * - 特化判定由 BattleGuideAccessImpl 的装配期标志承接；
 * - 生命周期特化钩子已由 {@link GuideSpecializedLifecycle} 承接，本子类不再覆写根对象方法。
 */
public class GuideBattleSession extends BattleSession {

    public GuideBattleSession(long battleId, String battleName) {
        this(battleId, battleName, DEFAULT_MINI_BATTLE_OBJ_NUM);
    }

    public GuideBattleSession(long battleId, String battleName, long miniBattleObjNum) {
        super(battleId, battleName, miniBattleObjNum);
        getCapabilityBundle().enableGuideBattleEventRule();
    }
    public GuideBattleSession(long battleId, String battleName, long miniBattleObjNum,
        BattleGraphInitializer initializer) {
        super(battleId, battleName, miniBattleObjNum, initializer);
        getCapabilityBundle().enableGuideBattleEventRule();
    }
}
