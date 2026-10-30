package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.concurrent.ConcurrentHashMap;

import com.gzc.just.play.last.war.sceneserver.ai.BehaviorTree;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHeroBehaviorTreeFactory;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 机器人 AI 系统：驱动 AI 玩家输入（行为树 tick）。
 */
public class RobotAiSystem {

    /** 对齐 C++ battle actor 100ms 心跳：机器人行为树总驱动不应比基线更粗。 */
    private static final long AI_TICK_INTERVAL_MS = 100L;

    private final BattleSession session;

    /** 标记玩家是否为 AI 机器人（由 BattleService/CreateBattle 下发）。 */
    private final ConcurrentHashMap<Long, Boolean> playerIsAiRobot = new ConcurrentHashMap<>();

    /** AI 玩家 -> 行为树（在 battle 线程内 tick）。 */
    private final ConcurrentHashMap<Long, BehaviorTree> playerRobotBehaviorTrees = new ConcurrentHashMap<>();

    /** AI 玩家 -> 上次 tick 时间（避免每 50ms 过度刷输入）。 */
    private final ConcurrentHashMap<Long, Long> playerRobotLastTickMillis = new ConcurrentHashMap<>();

    public RobotAiSystem(BattleSession session) {
        this.session = session;
    }

    public void onPlayerRemoved(long playerGuid) {
        if (playerGuid <= 0) {
            return;
        }
        playerIsAiRobot.remove(playerGuid);
        playerRobotBehaviorTrees.remove(playerGuid);
        playerRobotLastTickMillis.remove(playerGuid);
    }

    public void setPlayerIsAi(long playerGuid, boolean isAi) {
        if (playerGuid <= 0) {
            return;
        }
        if (isAi) {
            playerIsAiRobot.put(playerGuid, Boolean.TRUE);
        } else {
            onPlayerRemoved(playerGuid);
        }
    }

    public boolean isPlayerAi(long playerGuid) {
        return playerGuid > 0 && Boolean.TRUE.equals(playerIsAiRobot.get(playerGuid));
    }


    /**
     * 当 hero unit 注册到战斗时，如果其 owner 被标记为 AI，则创建行为树。
     */
    public void ensureRobotBehaviorTreeForHeroIfNeeded(GameUnit unit) {
        if (unit == null || !unit.isHero()) {
            return;
        }
        long heroObjGuid = unit.getObjectId();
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
        playerRobotBehaviorTrees.computeIfAbsent(playerGuid, k -> RobotHeroBehaviorTreeFactory.createForHero(unit));
    }

    public void tick(long nowMillis) {
        if (playerRobotBehaviorTrees.isEmpty()) {
            return;
        }
        for (var e : playerRobotBehaviorTrees.entrySet()) {
            long playerGuid = e.getKey();
            BehaviorTree tree = e.getValue();
            if (playerGuid <= 0 || tree == null) {
                continue;
            }

            long last = playerRobotLastTickMillis.getOrDefault(playerGuid, 0L);
            if (nowMillis - last < AI_TICK_INTERVAL_MS) {
                continue;
            }

            GameUnit owner = tree.getOwner();
            if (owner == null || owner.isDead() || owner.isDestroyed() || !owner.isActive()) {
                continue;
            }

            tree.tick(nowMillis);
            playerRobotLastTickMillis.put(playerGuid, nowMillis);
        }
    }
}
