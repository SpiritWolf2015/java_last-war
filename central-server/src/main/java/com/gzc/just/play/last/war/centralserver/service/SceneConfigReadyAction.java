package com.gzc.just.play.last.war.centralserver.service;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** SceneServer 配置就绪结果的具名动作，仅在 central 全局 actor 内执行。 */
public class SceneConfigReadyAction implements Consumer<Boolean> {

    private final MatchmakingService service;

    private final List<PlayerQueueInfo> players;

    private final int mapId;

    private final Map<Integer, Integer> aiRobots;

    /**
     * @param service 匹配服务
     * @param players 匹配玩家
     * @param mapId 地图 ID
     * @param aiRobots AI 补位表
     */
    public SceneConfigReadyAction(MatchmakingService service, List<PlayerQueueInfo> players, int mapId,
        Map<Integer, Integer> aiRobots) {
        this.service = service;
        this.players = players;
        this.mapId = mapId;
        this.aiRobots = aiRobots;
    }

    @Override
    public void accept(Boolean ready) {
        service.onSceneConfigReady(Boolean.TRUE.equals(ready), players, mapId, aiRobots);
    }
}
