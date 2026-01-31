package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 玩家与英雄/锁定目标等索引管理。
 * <p>
 * 说明：容器使用并发 Map，但业务语义上仍推荐 battle 线程单写。
 */
public class PlayerRegistry {

    /** 玩家 guid -> 英雄 objguid 映射（用于把输入消息路由到战斗实体）。 */
    private final ConcurrentHashMap<Long, Long> playerToHeroObjGuid = new ConcurrentHashMap<>();

    /** 英雄 objguid -> 玩家 guid（便于从单位反查玩家）。 */
    private final ConcurrentHashMap<Long, Long> heroObjGuidToPlayerGuid = new ConcurrentHashMap<>();

    /** 玩家 guid -> 锁定目标 objguid（对应 GCToSS.LockTar）。 */
    private final ConcurrentHashMap<Long, Long> playerLockedTargetObjGuid = new ConcurrentHashMap<>();

    /** 玩家 guid -> 是否为 OB/旁观者（上帝视角）。 */
    private final ConcurrentHashMap<Long, Boolean> playerIsObserver = new ConcurrentHashMap<>();


    public ConcurrentHashMap<Long, Long> getPlayerToHeroObjGuidMap() {
        return playerToHeroObjGuid;
    }

    public void removePlayer(long playerGuid) {
        if (playerGuid <= 0) {
            return;
        }
        Long heroObjGuid = playerToHeroObjGuid.remove(playerGuid);
        playerLockedTargetObjGuid.remove(playerGuid);
        playerIsObserver.remove(playerGuid);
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

    public void setLockedTarget(long playerGuid, long targetObjGuid) {
        if (playerGuid <= 0) {
            return;
        }
        if (targetObjGuid <= 0) {
            playerLockedTargetObjGuid.remove(playerGuid);
        } else {
            playerLockedTargetObjGuid.put(playerGuid, targetObjGuid);
        }
    }

    public Long getLockedTarget(long playerGuid) {
        return playerLockedTargetObjGuid.get(playerGuid);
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
     * 清理所有 "锁定目标 == objGuid" 的记录。
     */
    public void clearLockedTargetsReferencing(long objGuid) {
        if (objGuid <= 0) {
            return;
        }
        for (var e : playerLockedTargetObjGuid.entrySet()) {
            Long tar = e.getValue();
            if (tar != null && tar == objGuid) {
                playerLockedTargetObjGuid.remove(e.getKey(), tar);
            }
        }
    }
}
