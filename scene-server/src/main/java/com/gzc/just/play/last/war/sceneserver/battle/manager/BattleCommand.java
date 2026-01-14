package com.gzc.just.play.last.war.sceneserver.battle.manager;

/**
 * 战斗内命令：所有战斗世界“写入操作”应在 battle 虚拟线程内执行。
 * 非 battle 线程调用时，将命令投递到 {@link BattleInbox}，由 battle tick 统一执行。
 */
@FunctionalInterface
public interface BattleCommand {

    void execute(BattleSession session) throws Exception;
}
