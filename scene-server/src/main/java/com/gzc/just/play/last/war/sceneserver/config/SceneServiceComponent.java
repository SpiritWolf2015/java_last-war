package com.gzc.just.play.last.war.sceneserver.config;

import javax.inject.Singleton;

import dagger.Component;

import com.gzc.just.play.last.war.sceneserver.process.BattleSyncAllBattleInfoService;

/**
 * 场景服进程级显式工厂的编译期子图：由 {@code @Inject} 构造器构造，
 * 工厂只做 provision 转发，SHALL NOT 手写 {@code new} 构造第二套实例。
 */
@Singleton
@Component(modules = SceneMiscModule.class)
public interface SceneServiceComponent {

    /** 获取由图构造的 BattleSyncAllBattleInfoService。 */
    BattleSyncAllBattleInfoService battleSyncAllBattleInfoService();

    /** 由图构造的静态工厂入口。 */
    static SceneServiceComponent create() {
        return DaggerSceneServiceComponent.create();
    }
}
