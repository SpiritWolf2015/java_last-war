package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.SessionLifecycleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattlePlayer;
import com.gzc.just.play.last.war.sceneserver.battle.system.RobotAiSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;

/**
 * Battle 玩家成员与离场清理服务。
 * <p>
 * 集中托管 battle 内玩家影子表，以及玩家离场时对 runtime / sight / robot AI 的联动清理。
 * BattleSession 仅保留线程边界与 facade。
 */
@BattleScope
public class BattlePlayerMembershipService implements InBattleService {

    /** 战斗内值对象构造能力，由编译期图注入。 */
    private final BattleValueFactoryAccess battleValueFactoryAccess;

    private static final Logger LOGGER = LoggerFactory.getLogger(BattlePlayerMembershipService.class);

    private final Map<Long, BattlePlayer> players = new HashMap<>();

    private final BattlePlayerRuntimeService playerRuntimeService;

    private final SightSystem sightSystem;

    private final RobotAiSystem robotAiSystem;

    @Inject

    public BattlePlayerMembershipService(BattlePlayerRuntimeService playerRuntimeService,
        SightSystem sightSystem,
        RobotAiSystem robotAiSystem, BattleValueFactoryAccess battleValueFactoryAccess) {
        this.battleValueFactoryAccess = battleValueFactoryAccess;

        this.playerRuntimeService = playerRuntimeService;
        this.sightSystem = sightSystem;
        this.robotAiSystem = robotAiSystem;
    }

    public boolean addPlayer(long battleId,
        SessionLifecycleState battleState,
        long playerId,
        String playerName) {
        if (battleState != SessionLifecycleState.PREPARING) {
            LOGGER.warn("Cannot add player {} to battle {} that is not in PREPARING state", playerName, battleId);
            return false;
        }

        if (players.containsKey(playerId)) {
            LOGGER.warn("Player {} already exists in battle {}", playerName, battleId);
            return false;
        }

        BattlePlayer player = battleValueFactoryAccess.battlePlayer(playerId, playerName);
        players.put(playerId, player);
        LOGGER.info("Added player {} to battle {}", playerName, battleId);
        return true;
    }

    public boolean removePlayer(long battleId, long playerId) {
        BattlePlayer player = players.remove(playerId);

        playerRuntimeService.removePlayer(playerId);
        sightSystem.onPlayerRemoved(playerId);
        robotAiSystem.onPlayerRemoved(playerId);

        if (player != null) {
            LOGGER.info("Removed player {} from battle {}", player.getPlayerName(), battleId);
            return true;
        }
        return false;
    }

    public void setPlayerIsAi(long playerGuid, boolean isAi) {
        robotAiSystem.setPlayerIsAi(playerGuid, isAi);
    }

    public boolean isPlayerAi(long playerGuid) {
        return robotAiSystem.isPlayerAi(playerGuid);
    }

    public boolean containsPlayer(long playerId) {
        return players.containsKey(playerId);
    }

    public int getPlayerCount() {
        return players.size();
    }

    public List<BattlePlayer> getPlayers() {
        return new ArrayList<>(players.values());
    }
}
