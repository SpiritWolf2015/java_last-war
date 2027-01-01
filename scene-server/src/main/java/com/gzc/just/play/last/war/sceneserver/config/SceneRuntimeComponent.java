package com.gzc.just.play.last.war.sceneserver.config;

import javax.inject.Singleton;

import dagger.Component;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoAccess;
import com.gzc.just.play.last.war.sceneserver.bootstrap.SceneRuntimeBootstrap;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapManager;
import com.gzc.just.play.last.war.sceneserver.process.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.util.BattleMessageParser;

/**
 * 场景服进程级显式工厂的编译期子图：由 {@code @Inject} 构造器构造，
 * 工厂只做 provision 转发，SHALL NOT 手写 {@code new} 构造第二套实例。
 */
@Singleton
@Component(modules = SceneMiscModule.class)
public interface SceneRuntimeComponent {

    /** 获取由图构造的战斗信息能力窄接口。 */
    BattleInfoAccess battleInfoAccess();

    /** 获取由图构造的战斗中用户信息能力窄接口。 */
    BattleUserInfoAccess battleUserInfoAccess();

    /** 获取由图构造的 RobotAiConfigManager。 */
    RobotAiConfigManager robotAiConfigManager();

    /** 获取由图构造的 NavMapManager。 */
    NavMapManager navMapManager();

    /** 获取由图构造的 BattleMessageParser。 */
    BattleMessageParser battleMessageParser();

    /** 获取由图构造的 GateServerManager。 */
    GateServerManager gateServerManager();

    /** 获取由图构造的 SceneRuntimeBootstrap。 */
    SceneRuntimeBootstrap sceneRuntimeBootstrap();

    /** 由图构造的静态工厂入口。 */
    static SceneRuntimeComponent create() {
        return DaggerSceneRuntimeComponent.create();
    }
}
