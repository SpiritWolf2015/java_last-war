package com.gzc.just.play.last.war.sceneserver.battle.util;

import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleThreadContext;

/**
 * battle 线程门禁统一模板：收口 "线程判定 + 命令投递 + 同步/异步分支" 三步重复样板。
 * <p>
 * 线程归属判定统一来自 {@link BattleThreadContext}，与战斗根对象共享同一份状态；
 * 本类 SHALL NOT 自行判定线程、SHALL NOT 持有战斗根对象引用。
 * <p>
 * 提供三种 facade 模式，覆盖 BattleSession 中所有线程门禁调用：
 * <ul>
 *   <li>{@link #runVoid} — void 无返回值，异步时直接 return</li>
 *   <li>{@link #runBooleanWithResult} — 布尔返回值，异步时 return submitCommand 结果（null 表示同步）</li>
 *   <li>{@link #guardVoid} / {@link #guardBoolean} — 参数校验 + 门禁投递合一</li>
 * </ul>
 */
public final class BattleThreadGateHelper implements InBattleService {

    private final BattleThreadContext context;

    private final Predicate<BattleCommand> enqueueWrite;

    private final Function<BattleCommand, Boolean> enqueueWriteWithResult;

    public BattleThreadGateHelper(BattleThreadContext context,
        Predicate<BattleCommand> enqueueWrite,
        Function<BattleCommand, Boolean> enqueueWriteWithResult) {
        this.context = context;
        this.enqueueWrite = enqueueWrite;
        this.enqueueWriteWithResult = enqueueWriteWithResult;
    }

    /**
     * void 模式：异步时投递命令，同步时跳过。
     *
     * @return true 表示已走异步投递路径；false 表示调用方应继续同步执行
     */
    public boolean runVoid(BattleCommand command) {
        if (!context.shouldEnqueueToBattleThread()) {
            return false;
        }
        return enqueueWrite.test(command);
    }

    /**
     * Boolean result 模式：异步时返回 submitCommand 结果（非 null），同步时返回 null。
     *
     * @return null 表示调用方应继续同步执行；非 null 表示已走异步投递路径
     */
    public Boolean runBooleanWithResult(BattleCommand command) {
        if (!context.shouldEnqueueToBattleThread()) {
            return null;
        }
        return enqueueWriteWithResult.apply(command);
    }

    /**
     * 便捷 void 门禁：封装 "参数校验 + 门禁投递" 的三步合一。
     * <p>
     * 使用示例：
     * <pre>
     *   if (gate.guardVoid(heroObjGuid &lt;= 0, s -&gt; s.bindPlayerHeroObjGuid(playerId, heroObjGuid))) return;
     *   playerRuntimeService.bindPlayerHeroObjGuid(playerId, heroObjGuid);
     * </pre>
     *
     * @param shouldSkip 提前退出条件（如参数校验失败）
     * @param command    需要投递的异步命令
     * @return true 表示已跳过或已异步投递（调用方应 return）；false 表示同步路径
     */
    public boolean guardVoid(boolean shouldSkip, BattleCommand command) {
        if (shouldSkip) {
            return true;
        }
        return runVoid(command);
    }

    /**
     * 便捷带返回值门禁：封装 "参数校验 + 门禁投递 + 同步执行"。
     * <p>
     * 使用示例：
     * <pre>
     *   Boolean async = gate.guardBoolean(playerId &lt;= 0,
     *       s -&gt; s.addPlayer(playerId, playerName),
     *       () -&gt; playerMembershipService.addPlayer(battleId, state, playerId, playerName));
     *   if (async != null) return async;
     * </pre>
     *
     * @param shouldSkip 提前退出条件
     * @param command    需要投递的异步命令
     * @param syncAction 同步路径的执行逻辑
     * @return null 表示同步路径（调用方应继续）；非 null 表示异步路径结果或提前退出
     */
    public Boolean guardBoolean(boolean shouldSkip, BattleCommand command, Supplier<Boolean> syncAction) {
        if (shouldSkip) {
            // 提前退出时返回同步 action 的结果（通常为 false）
            return syncAction.get();
        }
        return runBooleanWithResult(command);
    }
}
