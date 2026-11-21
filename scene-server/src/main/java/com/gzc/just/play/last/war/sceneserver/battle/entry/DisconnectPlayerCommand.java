package com.gzc.just.play.last.war.sceneserver.battle.entry;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;

/**
 * 玩家断线的 battle 线程命令，以具名顶层类替代 lambda，符合 JVM 热更一文件一主体规范。
 */
public class DisconnectPlayerCommand implements BattleCommand {

    private final BattleService battleService;

    private final long uid;

    /**
     * 构造断线命令。
     *
     * @param battleService 战斗编排服务
     * @param uid           断线玩家 ID
     */
    public DisconnectPlayerCommand(BattleService battleService, long uid) {
        this.battleService = battleService;
        this.uid = uid;
    }

    @Override
    public void execute(BattleSession session) {
        battleService.handlePlayerDisconnection(uid);
    }
}
