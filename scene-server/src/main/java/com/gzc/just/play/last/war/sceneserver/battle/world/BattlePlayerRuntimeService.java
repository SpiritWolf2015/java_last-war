package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Collection;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 玩家运行态 / 英雄运行态服务。
 * <p>
 * 集中托管玩家与英雄绑定、锁定目标、observer 状态，以及 HeroRuntime 位置快照。
 * BattleSession 仅保留线程边界和 facade。
 */
public class BattlePlayerRuntimeService {

    private final PlayerRegistry playerRegistry = new PlayerRegistry();
    private final ConcurrentHashMap<Long, HeroRuntime> heroRuntimes = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, HeroSkillChaseRuntime> heroSkillChaseRuntimes = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, HeroMoveByPathRuntime> heroMoveByPathRuntimes = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, HeroAutoAttackRuntime> heroAutoAttackRuntimes = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, HeroStandAttackRuntime> heroStandAttackRuntimes = new ConcurrentHashMap<>();

    public PlayerRegistry getPlayerRegistry() {



        return playerRegistry;
    }

    public ConcurrentHashMap<Long, Long> getPlayerToHeroObjGuidMap() {
        return playerRegistry.getPlayerToHeroObjGuidMap();
    }

    public void removePlayer(long playerGuid) {
        Long heroObjGuid = playerRegistry.getPlayerHeroObjGuid(playerGuid);
        playerRegistry.removePlayer(playerGuid);
        heroSkillChaseRuntimes.remove(playerGuid);
        heroMoveByPathRuntimes.remove(playerGuid);
        heroAutoAttackRuntimes.remove(playerGuid);
        heroStandAttackRuntimes.remove(playerGuid);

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

    public void setLockedTarget(long playerGuid, long targetObjGuid) {
        playerRegistry.setLockedTarget(playerGuid, targetObjGuid);
    }

    public Long getLockedTarget(long playerGuid) {
        return playerRegistry.getLockedTarget(playerGuid);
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

    public void setWantUseSkill(long playerGuid,
                                int skillId,
                                long targetObjGuid,
                                double targetX,
                                double targetZ,
                                long nowMillis) {
        if (playerGuid <= 0 || skillId <= 0 || targetObjGuid <= 0) {
            clearWantUseSkill(playerGuid);
            return;
        }
        heroSkillChaseRuntimes.put(playerGuid,
                new HeroSkillChaseRuntime(playerGuid, skillId, targetObjGuid, targetX, targetZ, nowMillis));
    }

    public HeroSkillChaseRuntime getWantUseSkill(long playerGuid) {
        if (playerGuid <= 0) {
            return null;
        }
        return heroSkillChaseRuntimes.get(playerGuid);
    }

    public void refreshWantUseSkillMoveTarget(long playerGuid, double targetX, double targetZ, long nowMillis) {
        HeroSkillChaseRuntime runtime = getWantUseSkill(playerGuid);
        if (runtime != null) {
            runtime.updateMoveTarget(targetX, targetZ, nowMillis);
        }
    }

    public void clearWantUseSkill(long playerGuid) {
        if (playerGuid > 0) {
            heroSkillChaseRuntimes.remove(playerGuid);
        }
    }

    public void setMoveByPath(long playerGuid,
                              int pathIndex,
                              int nodeIndex,
                              boolean forward,
                              long nowMillis) {
        if (playerGuid <= 0 || pathIndex < 0 || nodeIndex < 0) {
            clearMoveByPath(playerGuid);
            return;
        }
        heroMoveByPathRuntimes.put(playerGuid,
                new HeroMoveByPathRuntime(playerGuid, pathIndex, nodeIndex, forward, nowMillis));
    }

    public HeroMoveByPathRuntime getMoveByPath(long playerGuid) {
        if (playerGuid <= 0) {
            return null;
        }
        return heroMoveByPathRuntimes.get(playerGuid);
    }

    public void clearMoveByPath(long playerGuid) {
        if (playerGuid > 0) {
            heroMoveByPathRuntimes.remove(playerGuid);
        }
    }

    public void setAutoAttack(long playerGuid, long targetObjGuid, long nowMillis) {
        if (playerGuid <= 0 || targetObjGuid <= 0) {
            clearAutoAttack(playerGuid);
            return;
        }
        heroAutoAttackRuntimes.put(playerGuid, new HeroAutoAttackRuntime(playerGuid, targetObjGuid, nowMillis));
    }

    public HeroAutoAttackRuntime getAutoAttack(long playerGuid) {
        if (playerGuid <= 0) {
            return null;
        }
        return heroAutoAttackRuntimes.get(playerGuid);
    }

    public void clearAutoAttack(long playerGuid) {
        if (playerGuid > 0) {
            heroAutoAttackRuntimes.remove(playerGuid);
        }
    }

    public void setStandAttack(long playerGuid, long nowMillis) {
        if (playerGuid <= 0) {
            clearStandAttack(playerGuid);
            return;
        }
        heroStandAttackRuntimes.compute(playerGuid, (ignored, runtime) -> {
            if (runtime == null) {
                return new HeroStandAttackRuntime(playerGuid, nowMillis);
            }
            runtime.refresh(nowMillis);
            return runtime;
        });
    }

    public HeroStandAttackRuntime getStandAttack(long playerGuid) {
        if (playerGuid <= 0) {
            return null;
        }
        return heroStandAttackRuntimes.get(playerGuid);
    }

    public void clearStandAttack(long playerGuid) {
        if (playerGuid > 0) {
            heroStandAttackRuntimes.remove(playerGuid);
        }
    }
}


