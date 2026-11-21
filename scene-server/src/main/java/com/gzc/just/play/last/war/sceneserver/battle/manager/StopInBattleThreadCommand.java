package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** 战斗停止 command：在 owner 线程内驱动生命周期协调器停止。 */
public class StopInBattleThreadCommand implements BattleCommand {

    /** 生命周期协调器。 */
    private final BattleLifecycleCoordinator lifecycleCoordinator;

    public StopInBattleThreadCommand(BattleLifecycleCoordinator lifecycleCoordinator) {
        this.lifecycleCoordinator = lifecycleCoordinator;
    }

    @Override
    public void execute(BattleSession session) {
        lifecycleCoordinator.stopInBattleThread();
    }
}
