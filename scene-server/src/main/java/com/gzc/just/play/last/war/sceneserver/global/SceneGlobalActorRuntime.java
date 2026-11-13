package com.gzc.just.play.last.war.sceneserver.global;

import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalActorRuntime;

/**
 * 场景服务器进程全局 actor：复用 common 通用骨架，线程名为 vt-scene-global-actor-。
 *
 * <p>继承基类的 {@code ProcessController} 层次契约；不配置 tick 节拍，保持批次 1 的纯命令队列
 * 行为不变。每场战斗的心跳仍由 {@code BattleActorRuntime} 在 owner 线程内驱动（design D2 / D7.1），
 * 本进程全局线程 SHALL NOT 承载 per-battle actor。
 * 保留类名与 Spring bean，供 {@code SceneNettyServer} 生命周期回调、
 * {@code EnhancedBattleSessionManager} 销毁回调与 {@code ProcessGraphEntry} 使用。
 */
@Component
public class SceneGlobalActorRuntime extends ProcessGlobalActorRuntime {

    /** 以场景服语义名构造全局 actor（无 tick 节拍）。 */
    public SceneGlobalActorRuntime() {
        super("scene-global-actor");
    }
}
