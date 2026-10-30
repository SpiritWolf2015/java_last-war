package com.gzc.just.play.last.war.sceneserver.battle.manager;

/**
 * 引导战斗 runtime。
 * <p>
 * 对齐 C++ `CSSGuideBattle : CSSBattle` 的子类语义：
 * - 仅由 `BattleType.GUIDE1` 建战路径创建；
 * - 默认启用 guide 受击规则；
 * - 通过明确的 guide specialization 能力标识承接 guide step 消息与后续长尾 hook。
 */
public class GuideBattleSession extends BattleSession {

    private volatile long lastGuideHeartbeatMillis;

    private volatile long lastGuideTimeoutCheckMillis;

    private volatile boolean guideFinishHookInvoked;

    public GuideBattleSession(long battleId, String battleName) {
        this(battleId, battleName, DEFAULT_MINI_BATTLE_OBJ_NUM);
    }

    public GuideBattleSession(long battleId, String battleName, long miniBattleObjNum) {
        super(battleId, battleName, miniBattleObjNum);
        enableGuideBattleEventRule();
    }

    @Override
    public boolean supportsGuideBattleSpecialization() {
        return true;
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
