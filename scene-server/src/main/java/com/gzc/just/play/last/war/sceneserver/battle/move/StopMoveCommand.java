package com.gzc.just.play.last.war.sceneserver.battle.move;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMovementAppService;

/**
 * 停止移动 battle 线程命令，替代 lambda，符合 JVM 热更一文件一主体规范。
 */
public class StopMoveCommand implements BattleCommand {

    private final BattleMovementAppService owner;

    private final long userId;

    /** 构造停止移动命令。 */
    public StopMoveCommand(BattleMovementAppService owner, long userId) {
        this.owner = owner;
        this.userId = userId;
    }

    @Override
    public void execute(BattleSession session) {
        owner.runStopMove(session, userId);
    }
}
