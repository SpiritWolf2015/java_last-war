package com.gzc.just.play.last.war.sceneserver.config;

import javax.inject.Singleton;

import dagger.Component;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoAccess;
import com.gzc.just.play.last.war.sceneserver.process.BattleSessionRegistry;
import com.gzc.just.play.last.war.sceneserver.process.PassiveSkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.UserNetRegistry;

/**
 * 场景服进程级显式工厂的编译期子图：由 {@code @Inject} 构造器构造，
 * 工厂只做 provision 转发，SHALL NOT 手写 {@code new} 构造第二套实例。
 */
@Singleton
@Component(modules = SceneMiscModule.class)
public interface SceneMiscComponent {

    /** 获取由图构造的 BattleSessionRegistry。 */
    BattleSessionRegistry battleSessionRegistry();

    /** 获取由图构造的 UserNetRegistry。 */
    UserNetRegistry userNetRegistry();

    /** 获取由图构造的战斗信息能力窄接口。 */
    BattleInfoAccess battleInfoAccess();

    /** 获取由图构造的战斗中用户信息能力窄接口。 */
    BattleUserInfoAccess battleUserInfoAccess();

    /** 获取由图构造的 PassiveSkillConfigManager。 */
    PassiveSkillConfigManager passiveSkillConfigManager();

    /** 由图构造的静态工厂入口。 */
    static SceneMiscComponent create() {
        return DaggerSceneMiscComponent.create();
    }
}
