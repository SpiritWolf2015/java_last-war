package com.gzc.just.play.last.war.sceneserver.process;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import javax.inject.Inject;
import javax.inject.Singleton;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoAccess;

/**
 * battle/session/user 三张核心索引表。
 * <p>
 * 只承接注册、解绑、查找与统计，不负责创建、结束或消息路由策略。
 */
@Singleton
public class BattleSessionRegistry implements ProcessService, BattleUnregisterSink {

    /** 战斗信息状态与派生计算能力，由编译期图注入。 */
    private final BattleInfoAccess battleInfoAccess;

    /** 由图构造的默认实例。 */
    @Inject
    public BattleSessionRegistry(BattleInfoAccess battleInfoAccess) {
        this.battleInfoAccess = battleInfoAccess;

    }

        /** 战斗ID到 BattleSession 的映射。 */
    private final HashMap<Long, BattleSession> battleSessions = new HashMap<>();

    /** 战斗ID到 BattleInfo 的映射。 */
    private final HashMap<Long, BattleInfo> battleInfos = new HashMap<>();

    /** 用户ID(=guid，稳定ID)到 battleId 的映射。 */
    private final HashMap<Long, Long> userToBattle = new HashMap<>();

    public void registerBattle(long battleId, BattleInfo battleInfo, BattleSession battleSession) {
        battleInfos.put(battleId, battleInfo);
        battleSessions.put(battleId, battleSession);
    }

    public void unregisterBattle(long battleId) {
        battleInfos.remove(battleId);
        battleSessions.remove(battleId);
    }

    public BattleSession getBattleSession(Long battleId) {
        return battleId == null ? null : battleSessions.get(battleId);
    }

    public BattleInfo getBattleInfo(Long battleId) {
        return battleId == null ? null : battleInfos.get(battleId);
    }

    public void bindUserToBattle(long userId, long battleId) {
        userToBattle.put(userId, battleId);
    }

    public Long unbindUserFromBattle(Long userId) {
        return userId == null ? null : userToBattle.remove(userId);
    }

    public Long getBattleIdByUser(Long userId) {
        return userId == null ? null : userToBattle.get(userId);
    }

    public BattleSession getUserBattleSession(Long userId) {
        Long battleId = getBattleIdByUser(userId);
        return battleId != null ? getBattleSession(battleId) : null;
    }

    public BattleInfo getUserBattleInfo(Long userId) {
        Long battleId = getBattleIdByUser(userId);
        return battleId != null ? getBattleInfo(battleId) : null;
    }

    public Collection<BattleSession> getBattleSessions() {
        return battleSessions.values();
    }

    public List<BattleInfo> getAllBattleInfos() {
        return new ArrayList<>(battleInfos.values());
    }

    public int getTotalBattleCount() {
        return battleInfos.size();
    }

    public int getTrackedPlayerCount() {
        return userToBattle.size();
    }

    public int getActiveBattleCount() {
        int count = 0;
        for (BattleInfo info : battleInfos.values()) {
            if (battleInfoAccess.getStatus(info) == BattleState.IN_PROGRESS) {
                count++;
            }
        }
        return count;
    }

    public void clearBattleMappings() {
        battleSessions.clear();
        battleInfos.clear();
        userToBattle.clear();
    }
}
