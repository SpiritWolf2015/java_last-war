package com.gzc.just.play.last.war.sceneserver.global;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalActorRuntime;
import com.gzc.just.play.last.war.sceneserver.process.GlobalActorCommandSink;

/**
 * 场景服务器进程全局 actor：复用 common 通用骨架，线程名为 vt-scene-global-actor-。
 *
 * <p>批次 8.2c-7 骨架对齐：与其它 5 服一致，本类由图（{@code BattleRootComponent} /
 * {@code ProcessSingletonModule}）构造并持有，SHALL NOT 由 Spring 容器扫描；
 * 启停由 {@code ProcessGraphEntry} 图入口承担，业务对象由启动壳显式接线。
 *
 * <p>继承基类的 {@code ProcessController} 层次契约；不配置 tick 节拍，保持批次 1 的纯命令队列
 * 行为不变。每场战斗的心跳仍由 {@code BattleActorRuntime} 在 owner 线程内驱动（design D2 / D7.1），
 * 本进程全局线程 SHALL NOT 承载 per-battle actor（D7.3 判定 4 的有意差异，SHALL NOT 记为已完整对齐）。
 */
public class SceneGlobalActorRuntime extends ProcessGlobalActorRuntime implements GlobalActorCommandSink {

    /** 以场景服语义名构造全局 actor（无 tick 节拍）。 */
    public SceneGlobalActorRuntime() {
        super("scene-global-actor");
    }
}
