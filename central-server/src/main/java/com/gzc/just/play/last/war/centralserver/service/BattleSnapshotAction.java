package com.gzc.just.play.last.war.centralserver.service;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.gzc.just.play.last.war.centralserver.battle.model.AiRobotIdentity;

/** ssId 快照的具名动作，仅在 central 全局 actor 内执行。 */
public class BattleSnapshotAction implements Consumer<Integer> {

    private final MatchmakingService service;

    private final long battleId;

    private final int mapId;

    private final List<PlayerQueueInfo> players;

    private final Map<Integer, Integer> aiRobots;

    private final Map<Integer, AiRobotIdentity> aiIdentities;

    /**
     * @param service 匹配服务
     * @param battleId 战斗 ID
     * @param mapId 地图 ID
     * @param players 匹配玩家
     * @param aiRobots AI 补位表
     * @param aiIdentities AI 身份表
     */
    public BattleSnapshotAction(MatchmakingService service, long battleId, int mapId,
        List<PlayerQueueInfo> players, Map<Integer, Integer> aiRobots,
        Map<Integer, AiRobotIdentity> aiIdentities) {
        this.service = service;
        this.battleId = battleId;
        this.mapId = mapId;
        this.players = players;
        this.aiRobots = aiRobots;
        this.aiIdentities = aiIdentities;
    }

    @Override
    public void accept(Integer ssid) {
        service.onSceneSsidReady(ssid, battleId, mapId, players, aiRobots, aiIdentities);
    }
}
