package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleSeed;
import com.gzc.just.play.last.war.sceneserver.battle.di.DaggerBattleRootComponent;
import com.gzc.just.play.last.war.sceneserver.battle.di.SpringBridgeModule;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.CommonWildMonsterConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideHurtBuildConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapObjConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;

/**
 * 测试侧统一入口：收口各测试文件里对战斗根对象的直接构造，
 * 改由 {@link BattleComponent} 装配，保证测试与生产走同一条对象图路径。
 *
 * <p>进程级配置使用未加载的默认实例，与旧「直接 new BattleSession」的 standalone 行为一致；
 * 战斗级对象由 Dagger 组件按每场战斗创建，跨用例互不影响。
 */
public final class BattleSessions {

    private static final BattleComponent.Factory COMPONENT_FACTORY = DaggerBattleRootComponent.builder()
        .springBridgeModule(new SpringBridgeModule(new NavMapManager(), new GuideHurtBuildConfigManager(),
            new MapObjConfigManager(), new AltarBornNpcConfigManager(), new CommonWildMonsterConfigManager(),
            new GuideBornNpcConfigManager(), new RobotAiConfigManager(), new PassiveSkillConfigManager(),
            new SkillConfigManager(), new UnitConfigManager()))
        .build()
        .battleComponentFactory();

    private BattleSessions() {
    }

    /**
     * 创建普通战斗 session。
     *
     * @param battleId 战斗 ID
     * @param battleName 战斗名称
     * @return 由组件装配的 session
     */
    public static BattleSession create(long battleId, String battleName) {
        return create(battleId, battleName, BattleInfo.BattleType.MATCH);
    }

    /**
     * 创建引导战 session。
     *
     * @param battleId 战斗 ID
     * @param battleName 战斗名称
     * @return 由组件装配的 GuideBattleSession
     */
    public static GuideBattleSession createGuide(long battleId, String battleName) {
        return (GuideBattleSession) create(battleId, battleName, BattleInfo.BattleType.GUIDE1);
    }

    private static BattleSession create(long battleId, String battleName, BattleInfo.BattleType battleType) {
        BattleSeed seed = new BattleSeed(battleId, battleName, BattleSession.DEFAULT_MINI_BATTLE_OBJ_NUM,
            battleType, null, null, null);
        return COMPONENT_FACTORY.create(seed).battleSession();
    }
}
