package com.gzc.just.play.last.war.sceneserver.battle.move;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMovementAppService;

/**
 * 方向移动 battle 线程命令，替代 lambda，符合 JVM 热更一文件一主体规范。
 */
public class DirectionalMoveCommand implements BattleCommand {

    private final BattleMovementAppService owner;

    private final long userId;

    private final double normalizedDirX;

    private final double normalizedDirZ;

    private final double speed;

    /** 构造方向移动命令。 */
    public DirectionalMoveCommand(BattleMovementAppService owner, long userId, double normalizedDirX,
        double normalizedDirZ, double speed) {
        this.owner = owner;
        this.userId = userId;
        this.normalizedDirX = normalizedDirX;
        this.normalizedDirZ = normalizedDirZ;
        this.speed = speed;
    }

    @Override
    public void execute(BattleSession session) {
        owner.runDirectionalMove(session, userId, normalizedDirX, normalizedDirZ, speed);
    }
}
