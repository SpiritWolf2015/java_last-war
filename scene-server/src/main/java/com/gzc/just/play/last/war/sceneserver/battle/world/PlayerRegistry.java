package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.HashMap;
import java.util.Map;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;

/**
 * 玩家与英雄/锁定目标等索引管理。
 * <p>
 * 说明：容器为普通 HashMap（对齐 C++ battle 逻辑层无锁），所有读写 SHALL 发生在 battle 线程；
 * 外部线程写入 SHALL 经 battle command 通道，不得依赖并发容器兜底。
 */
public class PlayerRegistry implements BattlePlayerLookup, InBattleDao {

    /** 玩家 guid -> 英雄 objguid 映射（用于把输入消息路由到战斗实体）。 */
    private final Map<Long, Long> playerToHeroObjGuid = new HashMap<>();

    /** 英雄 objguid -> 玩家 guid（便于从单位反查玩家）。 */
    private final Map<Long, Long> heroObjGuidToPlayerGuid = new HashMap<>();


    /** 玩家 guid -> 是否为 OB/旁观者（上帝视角）。 */
    private final Map<Long, Boolean> playerIsObserver = new HashMap<>();

    /**
     * 玩家 guid -> 是否为 AI 机器人。
     *
     * <p>与 {@code playerIsObserver} 同属玩家级属性：在英雄单位创建之前就已由建战流程确定，
     * 且 OB 玩家根本没有英雄，无法挂在单位上。英雄创建后的等价判定是
     * {@link com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero#isAiControlled()}
     * （对齐 C++ {@code CSSHero::IfAI()}）。
     */
    private final Map<Long, Boolean> playerIsAiRobot = new HashMap<>();

    public Map<Long, Long> getPlayerToHeroObjGuidMap() {
        return playerToHeroObjGuid;
    }

    public void removePlayer(long playerGuid) {
        if (playerGuid <= 0) {
            return;
        }
        Long heroObjGuid = playerToHeroObjGuid.remove(playerGuid);
        playerIsObserver.remove(playerGuid);
        playerIsAiRobot.remove(playerGuid);
        if (heroObjGuid != null && heroObjGuid > 0) {
            heroObjGuidToPlayerGuid.remove(heroObjGuid, playerGuid);
        }
    }

    public void bindPlayerHeroObjGuid(long playerGuid, long heroObjGuid) {
        if (playerGuid <= 0) {
            return;
        }

        // 允许 heroObjGuid==0：用于 OB/旁观者（没有可控英雄但需要加入 watcher 集合）。
        Long oldHero = playerToHeroObjGuid.put(playerGuid, heroObjGuid);
        if (oldHero != null && oldHero > 0 && oldHero != heroObjGuid) {
            heroObjGuidToPlayerGuid.remove(oldHero, playerGuid);
        }

        if (heroObjGuid > 0) {
            heroObjGuidToPlayerGuid.put(heroObjGuid, playerGuid);
        }
    }

    public Long getPlayerHeroObjGuid(long playerGuid) {
        return playerToHeroObjGuid.get(playerGuid);
    }

    public Long resolvePlayerGuidByHeroObjGuid(long heroObjGuid) {
        return heroObjGuidToPlayerGuid.get(heroObjGuid);
    }


    public void setObserver(long playerGuid, boolean isObserver) {
        if (playerGuid <= 0) {
            return;
        }
        if (isObserver) {
            playerIsObserver.put(playerGuid, Boolean.TRUE);
        } else {
            playerIsObserver.remove(playerGuid);
        }
    }

    public boolean isObserver(long playerGuid) {
        return Boolean.TRUE.equals(playerIsObserver.get(playerGuid));
    }

    /**
     * 返回玩家是否为 OB / 旁观者（{@link BattlePlayerLookup} 接口方法）。
     *
     * @param playerGuid 玩家 guid
     * @return 是 OB 时返回 true
     */
    @Override
    public boolean isPlayerObserver(long playerGuid) {
        return isObserver(playerGuid);
    }

    /**
     * 标记玩家是否为 AI 机器人。
     *
     * @param playerGuid 玩家 guid
     * @param isAiRobot  是否为 AI 机器人
     */
    public void setAiRobot(long playerGuid, boolean isAiRobot) {
        if (playerGuid <= 0) {
            return;
        }
        if (isAiRobot) {
            playerIsAiRobot.put(playerGuid, Boolean.TRUE);
            return;
        }
        playerIsAiRobot.remove(playerGuid);
    }

    /**
     * 返回玩家是否被标记为 AI 机器人。
     *
     * @param playerGuid 玩家 guid
     * @return 被标记为 AI 机器人时返回 true
     */
    public boolean isAiRobot(long playerGuid) {
        return playerGuid > 0 && Boolean.TRUE.equals(playerIsAiRobot.get(playerGuid));
    }
}
