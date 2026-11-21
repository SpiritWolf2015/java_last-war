package com.gzc.just.play.last.war.sceneserver.battle.util;

import java.util.function.Consumer;

import org.springframework.beans.factory.annotation.Autowired;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfoUtils;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;

/**
 * 统一 battle/session 定位与 command 提交壳层，避免各 app service 重复拼装模板代码。
 */
public class BattleCommandExecutor {

    @Autowired
    private BattleService battleService;

    @Autowired
    private EnhancedBattleSessionManager enhancedBattleSessionManager;

    public boolean executeInBattle(long userId, Consumer<BattleSession> action) {
        if (userId <= 0 || action == null) {
            return false;
        }

        BattleSession session = resolveBattleSession(userId);
        if (session == null) {
            return false;
        }

        session.submitCommand(new ConsumerBattleCommandAdapter(action));
        return true;
    }

    public boolean executeInProgressBattle(long userId, Consumer<BattleSession> action) {
        if (userId <= 0 || action == null) {
            return false;
        }

        BattleSession session = resolveInProgressBattleSession(userId);
        if (session == null) {
            return false;
        }

        session.submitCommand(new ConsumerBattleCommandAdapter(action));
        return true;
    }

    public BattleSession resolveBattleSession(long userId) {
        BattleInfo battle = resolveBattle(userId);
        if (battle == null) {
            return null;
        }
        return enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
    }

    public BattleSession resolveInProgressBattleSession(long userId) {
        BattleInfo battle = resolveBattle(userId);
        if (battle == null || BattleInfoUtils.getStatus(battle) != BattleState.IN_PROGRESS) {
            return null;
        }
        return enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
    }

    private BattleInfo resolveBattle(long userId) {
        if (userId <= 0) {
            return null;
        }

        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return null;
        }
        return battle;
    }
}
