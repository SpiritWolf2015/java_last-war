package com.gzc.just.play.last.war.sceneserver.battle.manager;

/**
 * 引导战斗 runtime。
 * <p>
 * 对齐 C++ `CSSGuideBattle : CSSBattle` 的子类语义：
 * - 仅由 `SceneBattleType.GUIDE1` 建战路径创建；
 * - 默认启用 guide 受击规则；
 * - 特化判定由 BattleGuideAccessImpl 的装配期标志承接；本子类只保留 A1 白名单生命周期钩子。
 */
public class GuideBattleSession extends BattleSession {

    private long lastGuideHeartbeatMillis;

    private long lastGuideTimeoutCheckMillis;

    private boolean guideFinishHookInvoked;

    public GuideBattleSession(long battleId, String battleName) {
        this(battleId, battleName, DEFAULT_MINI_BATTLE_OBJ_NUM);
    }

    public GuideBattleSession(long battleId, String battleName, long miniBattleObjNum) {
        super(battleId, battleName, miniBattleObjNum);
        getCapabilityBundle().enableGuideBattleEventRule();
    }

    @Override
    void processSpecializedHeartbeat(long nowMillis, long deltaMillis) {
        lastGuideHeartbeatMillis = nowMillis;
    }

    @Override
    void processSpecializedTimeout(long nowMillis) {
        lastGuideTimeoutCheckMillis = nowMillis;
    }

    @Override
    void onBattleFinished() {
        guideFinishHookInvoked = true;
    }

    long getLastGuideHeartbeatMillis() {
        return lastGuideHeartbeatMillis;
    }

    long getLastGuideTimeoutCheckMillis() {
        return lastGuideTimeoutCheckMillis;
    }

    boolean isGuideFinishHookInvoked() {
        return guideFinishHookInvoked;
    }
}
