package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.ai.HeroRobotAiState;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.process.PlayerAiRobotAccess;

/**
 * 机器人 AI 系统：驱动 AI 玩家输入（行为树 tick）。
 *
 * <p>本类**不持有任何玩家属性**：「是否 AI 机器人」是玩家级属性，与 OB 标记同属一类，
 * 放在玩家注册表（经 {@link PlayerAiRobotAccess} 访问，玩家还没英雄时就要有值）；英雄创建后的等价判定是
 * {@link Hero#isAiControlled()}（对齐 C++ {@code CSSHero::IfAI()}）。
 * 行为树本身随机器人 AI 组件（对齐 C++ {@code CSSAI_HeroRobot::m_pBTreeRoot}）挂在英雄单位上。
 *
 * <p>依赖经构造器显式声明：玩家注册表与单位注册表由装配方注入，本类 SHALL NOT 持有战斗根对象。
 */
@BattleScope
public class RobotAiSystem implements InBattleService {

    private final GameUnitQueryService gameUnitQueryService;

    private final HeroService heroService;

    private final HeroAiStateService heroAiStateService;

    private final RobotHeroBehaviorTreeService robotHeroBehaviorTreeService;

    private final PlayerAiRobotAccess playerRegistry;

    private final UnitRegistry unitRegistry;

    /**
     * @param playerRegistry 玩家注册表
     * @param unitRegistry 单位注册表
     */
    @Inject
        public RobotAiSystem(PlayerAiRobotAccess playerRegistry, UnitRegistry unitRegistry,
        GameUnitQueryService gameUnitQueryService,
                HeroService heroService, HeroAiStateService heroAiStateService,
            RobotHeroBehaviorTreeService robotHeroBehaviorTreeService) {
        this.gameUnitQueryService = gameUnitQueryService;
        this.heroService = heroService;
        this.heroAiStateService = heroAiStateService;
        this.robotHeroBehaviorTreeService = robotHeroBehaviorTreeService;
        this.playerRegistry = playerRegistry;
        this.unitRegistry = unitRegistry;
    }

    /**
     * 玩家离场：清掉 AI 标记并停掉其英雄的行为树。
     *
     * @param playerGuid 玩家 guid
     */
    public void onPlayerRemoved(long playerGuid) {
        if (playerGuid <= 0) {
            return;
        }
        playerRegistry.setAiRobot(playerGuid, false);
        demoteRobotAiForPlayer(playerGuid);
    }

    private void demoteRobotAiForPlayer(long playerGuid) {
        for (GameUnit unit : unitRegistry.getAllUnits()) {
            if (!(unit instanceof Hero hero) || hero.getUserId() != playerGuid) {
                continue;
            }
            gameUnitQueryService.getBehaviorAccess(hero).demoteRobotAi(hero);
        }
    }

    /**
     * 标记玩家是否为 AI 机器人。
     *
     * <p>标记为 AI 时，若其英雄单位已注册则立即升级 AI 组件并建树；英雄尚未注册的，
     * 由英雄注册阶段（{@link #ensureRobotBehaviorTreeForHeroIfNeeded}）按玩家级标记补触发。
     *
     * @param playerGuid 玩家 guid
     * @param isAi       是否为 AI 机器人
     */
    public void setPlayerIsAi(long playerGuid, boolean isAi) {
        if (playerGuid <= 0) {
            return;
        }
        playerRegistry.setAiRobot(playerGuid, isAi);
        if (!isAi) {
            demoteRobotAiForPlayer(playerGuid);
            return;
        }
        Long heroObjGuid = playerRegistry.getPlayerHeroObjGuid(playerGuid);
        if (heroObjGuid != null && heroObjGuid > 0) {
            ensureRobotBehaviorTreeForHeroIfNeeded(unitRegistry.getUnit(heroObjGuid));
        }
    }

    /**
     * 返回玩家是否由 AI 驱动。
     *
     * <p>英雄已注册时以英雄自身为准（对齐 C++ {@code CSSHero::IfAI()}）；
     * 英雄尚未注册时以玩家级标记为准，保证「已标记但英雄未创建」的窗口期内判定不丢。
     *
     * @param playerGuid 玩家 guid
     * @return 由 AI 驱动时返回 true
     */
    public boolean isPlayerAi(long playerGuid) {
        if (playerGuid <= 0) {
            return false;
        }
        Long heroObjGuid = playerRegistry.getPlayerHeroObjGuid(playerGuid);
        if (heroObjGuid != null && heroObjGuid > 0) {
            GameUnit unit = unitRegistry.getUnit(heroObjGuid);
            if (unit instanceof Hero hero && heroService.isAiControlled(hero)) {
                return true;
            }
        }
        return playerRegistry.isAiRobot(playerGuid);
    }

    /**
     * 英雄单位注册到战斗时，若其 owner 被标记为 AI，则升级 AI 组件并创建行为树。
     *
     * <p>触发条件 SHALL 用玩家级标记，SHALL NOT 用 {@link Hero#isAiControlled()}——
     * 否则「没有触发 → 不升级 → 判定为 false」会形成死锁。
     *
     * @param unit 英雄单位
     */
    public void ensureRobotBehaviorTreeForHeroIfNeeded(GameUnit unit) {
        if (!(unit instanceof Hero hero)) {
            return;
        }
        long heroObjGuid = hero.getObjectId();
        if (heroObjGuid <= 0) {
            return;
        }
        Long playerGuid = playerRegistry.resolvePlayerGuidByHeroObjGuid(heroObjGuid);
        if (playerGuid == null || playerGuid <= 0) {
            return;
        }
        if (!playerRegistry.isAiRobot(playerGuid)) {
            return;
        }
        HeroRobotAiState robotAi = gameUnitQueryService.getBehaviorAccess(hero).ensureRobotAi(hero);
        if (robotAi.getBehaviorTree() == null) {
            robotAi.setBehaviorTree(robotHeroBehaviorTreeService.createForHero(hero));
        }
    }

    /**
     * 驱动本战斗内所有机器人英雄的行为树心跳。
     *
     * @param nowMillis 当前毫秒时间戳
     */
    public void tick(long nowMillis) {
        for (GameUnit unit : unitRegistry.getAllUnits()) {
            if (!(unit instanceof Hero hero)) {
                continue;
            }
            if (hero.getHeroAi() instanceof HeroRobotAiState robotAi) {
                heroAiStateService.tickBehaviorTree(robotAi, nowMillis);
            }
        }
    }
}
