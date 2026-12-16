package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Map;
import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.ai.HeroAiState;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleHeroAiQueryService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 玩家意图查询能力承载者。
 *
 * <p>早构造、不依赖战斗根对象；装配末尾由 BattleAssembler 一次性 bind 实际承载者，供单位对象图按能力域注入。
 */
@BattleScope
public class BattlePlayerIntentLookupImpl implements BattlePlayerIntentLookup, InBattleService {
    @Inject
    public BattlePlayerIntentLookupImpl() {
    }

    /** 战斗命令入口窄接口。 */
    private BattleCommandAccess commandAccess;

    /** 玩家映射只读窄接口。 */
    private BattlePlayerLookup playerLookup;

    /** 玩家运行态服务。 */
    private BattlePlayerRuntimeService playerRuntimeService;

    /** 英雄 AI 查询服务。 */
    private BattleHeroAiQueryService heroAiQueryService;

    /** 由 BattleAssembler 在全部承载者构造完成后一次性注入。 */
    public void bindDependencies(BattleCommandAccess commandAccess,
        BattlePlayerLookup playerLookup, BattlePlayerRuntimeService playerRuntimeService,
        BattleHeroAiQueryService heroAiQueryService) {
        this.commandAccess = commandAccess;
        this.playerLookup = playerLookup;
        this.playerRuntimeService = playerRuntimeService;
        this.heroAiQueryService = heroAiQueryService;
    }

    @Override
    public HeroRuntime getHeroRuntime(long heroObjGuid) {
        return playerRuntimeService.getHeroRuntime(heroObjGuid);
    }

    @Override
    public void clearWantUseSkill(long playerId) {
        commandAccess.clearWantUseSkill(playerId);
    }

    @Override
    public void setMoveByPath(long playerId, int pathIndex, int nodeIndex, boolean forward, long nowMillis) {
        commandAccess.setMoveByPath(playerId, pathIndex, nodeIndex, forward, nowMillis);
    }

    @Override
    public void clearMoveByPath(long playerId) {
        commandAccess.clearMoveByPath(playerId);
    }

    @Override
    public void setAutoAttack(long playerId, long targetObjGuid, long nowMillis) {
        commandAccess.setAutoAttack(playerId, targetObjGuid, nowMillis);
    }

    @Override
    public boolean isAutoAttacking(long playerId) {
        HeroAiState heroAi = heroAiQueryService.resolveHeroAi(playerId);
        return heroAi != null && heroAi.isAutoAttacking();
    }

    @Override
    public void clearAutoAttack(long playerId) {
        commandAccess.clearAutoAttack(playerId);
    }

    @Override
    public Long getLockedTarget(long playerGuid) {
        GameUnit hero = heroAiQueryService.resolveHeroUnit(playerGuid);
        if (hero == null) {
            return null;
        }
        long locked = hero.getLockedTargetObjGuid();
        return locked > 0 ? locked : null;
    }

    @Override
    public Long getPlayerHeroObjGuid(long playerGuid) {
        return playerLookup.getPlayerHeroObjGuid(playerGuid);
    }

    @Override
    public Long resolvePlayerGuidByHeroObjGuid(long heroObjGuid) {
        return playerLookup.resolvePlayerGuidByHeroObjGuid(heroObjGuid);
    }

    @Override
    public boolean isPlayerObserver(long playerGuid) {
        return playerLookup.isPlayerObserver(playerGuid);
    }

    @Override
    public Map<Long, Long> getPlayerToHeroObjGuidMap() {
        return playerLookup.getPlayerToHeroObjGuidMap();
    }
}
