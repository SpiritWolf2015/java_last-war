package com.gzc.just.play.last.war.sceneserver.battle.action;

import java.util.function.Consumer;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSpecialActionAppService;

/**
 * 爆气动作的 battle 线程 Consumer，替代 lambda，符合 JVM 热更一文件一主体规范。
 */
public class GasExplosionAction implements Consumer<BattleSession> {

    private final BattleSpecialActionAppService owner;

    private final long userId;

    /** 构造爆气动作。 */
    public GasExplosionAction(BattleSpecialActionAppService owner, long userId) {
        this.owner = owner;
        this.userId = userId;
    }

    @Override
    public void accept(BattleSession session) {
        owner.runGasExplosion(session, userId);
    }
}
