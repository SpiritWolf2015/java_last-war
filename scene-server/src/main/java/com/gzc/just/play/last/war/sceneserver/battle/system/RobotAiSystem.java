package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.HashMap;
import java.util.Map;

import com.gzc.just.play.last.war.sceneserver.ai.HeroRobotAiController;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHeroBehaviorTreeFactory;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 机器人 AI 系统：驱动 AI 玩家输入（行为树 tick）。
 *
 * <p>本类只保留「玩家是否为 AI 机器人」这一玩家级标记；行为树本身随机器人 AI 组件
 * （对齐 C++ {@code CSSAI_HeroRobot::m_pBTreeRoot}）挂在英雄单位上，随单位生命周期销毁。
 */
public class RobotAiSystem {

    private final BattleSession session;

    /** 标记玩家是否为 AI 机器人（由 BattleService/CreateBattle 下发）。 */
    private final Map<Long, Boolean> playerIsAiRobot = new HashMap<>();

    /**
     * 构造机器人 AI 系统。
     *
     * @param session 所属战斗
     */
    public RobotAiSystem(BattleSession session) {
        this.session = session;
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
        playerIsAiRobot.remove(playerGuid);
        clearBehaviorTreeOfPlayer(playerGuid);
    }

    private void clearBehaviorTreeOfPlayer(long playerGuid) {
        for (GameUnit unit : session.getUnitRegistry().getAllUnits()) {
            if (!(unit instanceof Hero hero) || hero.getUserId() != playerGuid) {
                continue;
            }
            if (hero.getHeroAi() instanceof HeroRobotAiController robotAi) {
                robotAi.clearBehaviorTree();
            }
        }
    }

    /**
     * 标记玩家是否为 AI 机器人；标记为 AI 时若其英雄单位已存在则立即升级 AI 组件。
     *
     * @param playerGuid 玩家 guid
     * @param isAi       是否为 AI 机器人
     */
    public void setPlayerIsAi(long playerGuid, boolean isAi) {
        if (playerGuid <= 0) {
            return;
        }
        if (isAi) {
            playerIsAiRobot.put(playerGuid, Boolean.TRUE);
            Long heroObjGuid = session.getPlayerHeroObjGuid(playerGuid);
            if (heroObjGuid != null && heroObjGuid > 0) {
                ensureRobotBehaviorTreeForHeroIfNeeded(session.getUnit(heroObjGuid));
            }
            return;
        }
        onPlayerRemoved(playerGuid);
    }

    /**
     * 返回玩家是否为 AI 机器人。
     *
     * @param playerGuid 玩家 guid
     * @return 是 AI 机器人时返回 true
     */
    public boolean isPlayerAi(long playerGuid) {
        return playerGuid > 0 && Boolean.TRUE.equals(playerIsAiRobot.get(playerGuid));
    }

    /**
     * 英雄单位注册到战斗时，若其 owner 被标记为 AI，则升级 AI 组件并创建行为树。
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
        Long playerGuid = session.resolvePlayerGuidByHeroObjGuid(heroObjGuid);
        if (playerGuid == null || playerGuid <= 0) {
            return;
        }
        if (!Boolean.TRUE.equals(playerIsAiRobot.get(playerGuid))) {
            return;
        }
        HeroRobotAiController robotAi = hero.ensureRobotAi();
        if (robotAi.getBehaviorTree() == null) {
            robotAi.setBehaviorTree(RobotHeroBehaviorTreeFactory.createForHero(hero));
        }
    }

    /**
     * 驱动本战斗内所有机器人英雄的行为树心跳。
     *
     * @param nowMillis 当前毫秒时间戳
     */
    public void tick(long nowMillis) {
        for (GameUnit unit : session.getUnitRegistry().getAllUnits()) {
            if (!(unit instanceof Hero hero)) {
                continue;
            }
            if (hero.getHeroAi() instanceof HeroRobotAiController robotAi) {
                robotAi.tickBehaviorTree(nowMillis);
            }
        }
    }
}
