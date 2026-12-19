package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.ai.HeroAiState;
import com.gzc.just.play.last.war.sceneserver.ai.HeroRobotAiState;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerRuntimeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 英雄 AI 状态查询能力承载者（B5）：从 {@code BattleSession} 迁出 7 个内聚的 AI 查询方法。
 *
 * <p>原方法链为 {@code resolveHeroUnit → resolveHeroAi → resolveRobotAi / getHeroAi /
 * isChasingSkill / isMovingByPath / isStandAttacking}，依赖玩家运行态服务与单位只读查询，
 * 均为无副作用的只读访问。本类不反向依赖根对象。
 */
@BattleScope
public class BattleHeroAiQueryService implements InBattleService {

    private final BattlePlayerRuntimeService playerRuntimeService;

    private final BattleUnitLookup unitLookup;

    /**
     * 构造承载者。
     *
     * @param playerRuntimeService 玩家运行态服务（取玩家英雄 objGuid）
     * @param unitLookup 单位只读查询
     */
    @Inject
    public BattleHeroAiQueryService(BattlePlayerRuntimeService playerRuntimeService,
        BattleUnitLookup unitLookup) {
        this.playerRuntimeService = playerRuntimeService;
        this.unitLookup = unitLookup;
    }

    /** 解析玩家英雄单位（无英雄时返回 null）。 */
    public GameUnit resolveHeroUnit(long playerGuid) {
        Long heroObjGuid = playerRuntimeService.getPlayerHeroObjGuid(playerGuid);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return null;
        }
        return unitLookup.getUnit(heroObjGuid);
    }

    /** 解析玩家英雄的 AI 状态（无英雄或非 Hero 时返回 null）。 */
    public HeroAiState resolveHeroAi(long playerGuid) {
        GameUnit hero = resolveHeroUnit(playerGuid);
        return hero instanceof Hero heroUnit ? heroUnit.getHeroAi() : null;
    }

    /** 解析玩家英雄的机器人 AI 状态（非机器人时返回 null）。 */
    public HeroRobotAiState resolveRobotAi(long playerGuid) {
        HeroAiState heroAi = resolveHeroAi(playerGuid);
        return heroAi instanceof HeroRobotAiState robotAi ? robotAi : null;
    }

    /** 取玩家英雄的 AI 状态。 */
    public HeroAiState getHeroAi(long playerGuid) {
        return resolveHeroAi(playerGuid);
    }

    /** 英雄 AI 是否正在追击技能。 */
    public boolean isChasingSkill(long playerId) {
        HeroAiState heroAi = resolveHeroAi(playerId);
        return heroAi != null && heroAi.isChasingSkill();
    }

    /** 英雄机器人 AI 是否正在按路径移动。 */
    public boolean isMovingByPath(long playerId) {
        HeroRobotAiState robotAi = resolveRobotAi(playerId);
        return robotAi != null && robotAi.isMovingByPath();
    }

    /** 英雄 AI 是否正在站立攻击。 */
    public boolean isStandAttacking(long playerId) {
        HeroAiState heroAi = resolveHeroAi(playerId);
        return heroAi != null && heroAi.isStandAttacking();
    }
}
