package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Map;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/**
 * 玩家意图查询能力承载者。
 *
 * <p>早构造、只依赖战斗根对象；运行期把能力方法委托回根对象，供单位对象图按能力域注入。
 */
public class BattlePlayerIntentLookupImpl implements BattlePlayerIntentLookup, InBattleService {

    private final BattleSession session;

    public BattlePlayerIntentLookupImpl(BattleSession session) {
        this.session = session;
    }

    @Override
    public HeroRuntime getHeroRuntime(long heroObjGuid) {
        return session.getPartialGateway().getHeroRuntime(heroObjGuid);
    }

    @Override
    public void clearWantUseSkill(long playerId) {
        session.getCapabilityBundle().clearWantUseSkill(playerId);
    }

    @Override
    public void setMoveByPath(long playerId, int pathIndex, int nodeIndex, boolean forward, long nowMillis) {
        session.getCapabilityBundle().setMoveByPath(playerId, pathIndex, nodeIndex, forward, nowMillis);
    }

    @Override
    public void clearMoveByPath(long playerId) {
        session.getCapabilityBundle().clearMoveByPath(playerId);
    }

    @Override
    public void setAutoAttack(long playerId, long targetObjGuid, long nowMillis) {
        session.getCapabilityBundle().setAutoAttack(playerId, targetObjGuid, nowMillis);
    }

    @Override
    public boolean isAutoAttacking(long playerId) {
        return session.isAutoAttacking(playerId);
    }

    @Override
    public void clearAutoAttack(long playerId) {
        session.getCapabilityBundle().clearAutoAttack(playerId);
    }

    @Override
    public Long getLockedTarget(long playerGuid) {
        return session.getLockedTarget(playerGuid);
    }

    @Override
    public Long getPlayerHeroObjGuid(long playerGuid) {
        return session.getLookupGateway().getPlayerHeroObjGuid(playerGuid);
    }

    @Override
    public Long resolvePlayerGuidByHeroObjGuid(long heroObjGuid) {
        return session.getLookupGateway().resolvePlayerGuidByHeroObjGuid(heroObjGuid);
    }

    @Override
    public boolean isPlayerObserver(long playerGuid) {
        return session.getLookupGateway().isPlayerObserver(playerGuid);
    }

    @Override
    public Map<Long, Long> getPlayerToHeroObjGuidMap() {
        return session.getLookupGateway().getPlayerToHeroObjGuidMap();
    }
}
