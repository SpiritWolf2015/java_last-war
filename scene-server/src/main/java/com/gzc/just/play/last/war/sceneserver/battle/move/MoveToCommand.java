package com.gzc.just.play.last.war.sceneserver.battle.move;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMovementAppService;

/**
 * 定点移动 battle 线程命令，替代 lambda，符合 JVM 热更一文件一主体规范。
 */
public class MoveToCommand implements BattleCommand {

    private final BattleMovementAppService owner;

    private final long userId;

    private final double targetX;

    private final double targetZ;

    private final double speed;

    /** 构造定点移动命令。 */
    public MoveToCommand(BattleMovementAppService owner, long userId, double targetX, double targetZ,
        double speed) {
        this.owner = owner;
        this.userId = userId;
        this.targetX = targetX;
        this.targetZ = targetZ;
        this.speed = speed;
    }

    @Override
    public void execute(BattleSession session) {
        owner.runMoveTo(session, userId, targetX, targetZ, speed);
    }
}
