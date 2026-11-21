package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** 命令执行器：把 {@link BattleCommand} 绑定到本场战斗根对象后执行。 */
@FunctionalInterface
public interface CommandExecutor {

    /**
     * 执行一条战斗命令。
     *
     * @param command 待执行命令
     * @throws Exception 命令执行异常，由调用方统一记录
     */
    void execute(BattleCommand command) throws Exception;
}
