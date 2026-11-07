package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;

/**
 * 玩家运行态 / 英雄运行态服务。
 *
 * <p>职责边界：只托管两类「按 guid 索引、且不由单位自身持有」的运行态——
 * <ol>
 *   <li>{@link PlayerRegistry}：玩家 guid 与英雄 objguid 的双向绑定、OB 标记；</li>
 *   <li>{@code heroRuntimes}：英雄出生点与当前位置快照（按英雄 objguid 索引）。</li>
 * </ol>
 *
 * <p>已迁出、本类 SHALL NOT 再持有的状态（均在 C++ 里挂在单位或其 AI 组件上，
 * 此前按玩家 guid 建索引只是因为 Java 缺少对应层级）：
 * <ul>
 *   <li>锁定目标 → {@link com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit}
 *       （对齐 C++ {@code CSSGameUnit::GetLockedTargetGUID}）；</li>
 *   <li>自动普攻 / 站立普攻 / 追击施法 →
 *       {@link com.gzc.just.play.last.war.sceneserver.ai.HeroAiController}
 *       （对齐 C++ {@code CSSAI_Hero}）；</li>
 *   <li>按路径移动 / 机器人行为树 →
 *       {@link com.gzc.just.play.last.war.sceneserver.ai.HeroRobotAiController}
 *       （对齐 C++ {@code CSSAI_HeroRobot}）。</li>
 * </ul>
 *
 * <p>容器为普通 {@code HashMap}：本类状态只被 battle owner 线程读写，
 * 外部线程写入 SHALL 经 battle command 通道，不得依赖并发容器兜底。
 */
public class BattlePlayerRuntimeService implements InBattleService {

    private final PlayerRegistry playerRegistry = new PlayerRegistry();

    private final Map<Long, HeroRuntime> heroRuntimes = new HashMap<>();

    public PlayerRegistry getPlayerRegistry() {

        return playerRegistry;
    }

    public Map<Long, Long> getPlayerToHeroObjGuidMap() {
        return playerRegistry.getPlayerToHeroObjGuidMap();
    }

    public void removePlayer(long playerGuid) {
        Long heroObjGuid = playerRegistry.getPlayerHeroObjGuid(playerGuid);
        playerRegistry.removePlayer(playerGuid);

        if (heroObjGuid != null && heroObjGuid > 0) {
            heroRuntimes.remove(heroObjGuid);
        }

    }

    public void bindPlayerHeroObjGuid(long playerGuid, long heroObjGuid) {
        playerRegistry.bindPlayerHeroObjGuid(playerGuid, heroObjGuid);
    }

    public Long getPlayerHeroObjGuid(long playerGuid) {
        return playerRegistry.getPlayerHeroObjGuid(playerGuid);
    }

    public Long resolvePlayerGuidByHeroObjGuid(long heroObjGuid) {
        return playerRegistry.resolvePlayerGuidByHeroObjGuid(heroObjGuid);
    }


    public void setPlayerObserver(long playerGuid, boolean isObserver) {
        playerRegistry.setObserver(playerGuid, isObserver);
    }

    public boolean isPlayerObserver(long playerGuid) {
        return playerRegistry.isObserver(playerGuid);
    }

    public void initHeroRuntime(long heroObjGuid, int camp, int heroTypeId, int x, int z, int angle) {
        if (heroObjGuid <= 0) {
            return;
        }
        heroRuntimes.put(heroObjGuid, new HeroRuntime(heroObjGuid, camp, heroTypeId, x, z, angle));
    }

    public void updateHeroPos(long heroObjGuid, int x, int z, int angle) {
        if (heroObjGuid <= 0) {
            return;
        }
        HeroRuntime runtime = heroRuntimes.get(heroObjGuid);
        if (runtime != null) {
            runtime.setPos(x, z, angle);
        }
    }

    public HeroRuntime getHeroRuntime(long heroObjGuid) {
        return heroRuntimes.get(heroObjGuid);
    }

    public Collection<HeroRuntime> getAllHeroRuntimes() {
        return heroRuntimes.values();
    }

}
