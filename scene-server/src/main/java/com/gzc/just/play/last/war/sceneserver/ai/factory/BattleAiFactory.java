package com.gzc.just.play.last.war.sceneserver.ai.factory;

import com.gzc.just.play.last.war.sceneserver.ai.AIConfig;
import com.gzc.just.play.last.war.sceneserver.ai.AIController;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * AI 运行时工厂：承接 {@link AIController} 的创建。
 *
 * <p>对齐 design D4：AIController 带运行时参数（owner）创建，构造器注入不适用；
 * 由本工厂按 owner 的 NPC 类型装配对应的 {@link AIConfig}，对外暴露带运行时参数的创建方法。
 * 调用方 SHALL NOT 再直接 new AIController 或经静态入口创建。
 *
 * <p>per-battle 实例：每场战斗一份，由 BattleSession 持有，后续阶段迁入 BattleComponent 图。
 */
public class BattleAiFactory implements InBattleService {

    /**
     * 按单位类型创建 NPC AI 控制器。
     *
     * @param owner AI 所属单位
     * @return 已装配对应 AI 配置的控制器
     */
    public AIController createForUnit(GameUnit owner) {
        if (owner instanceof NPC npc) {
            return new AIController(owner, buildNpcConfig(npc));
        }
        return new AIController(owner, AIConfig.createDefault());
    }

    private static AIConfig buildNpcConfig(NPC npc) {
        if (npc == null) {
            return AIConfig.createDefault();
        }
        return switch (GameUnitService.getBehaviorAccess(npc).resolveAiKind(npc)) {
            case SOLDIER -> AIConfig.createSoldierDefault();
            case WILD -> AIConfig.createWildDefault();
            case BUILDING -> AIConfig.createBuildingDefault();
            case DEFAULT -> AIConfig.createDefault();
        };
    }
}
