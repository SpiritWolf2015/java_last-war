package com.gzc.just.play.last.war.sceneserver.ai.robot;

import javax.inject.Inject;

import lombok.Getter;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.AIConfigService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroAutoAttackService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroService;
import com.gzc.just.play.last.war.sceneserver.battle.system.NpcAiKindService;
import com.gzc.just.play.last.war.sceneserver.battle.system.NpcService;
import com.gzc.just.play.last.war.sceneserver.battle.system.RobotPathRuntimeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;

/**
 * 本场机器人行为树节点的依赖集合：由图构造为战斗级单例，经配置管理器传入每个节点。
 *
 * <p>节点按配置为每机器人动态创建，不能由图直接构造；本承载者把节点原本手工 new 的
 * 无状态 service 收口为本场唯一实例，避免跨战斗共享与进程级配置管理器持有战斗态。
 */
@Getter
@BattleScope
public class BattleAiNodeDeps implements InBattleService {
    private final GameUnitQueryService gameUnitQueryService;

    private final AIConfigService aiConfigService;

    private final HeroAutoAttackService heroAutoAttackService;

    private final CampRelationService campRelationService;

    private final HeroService heroService;

    private final GameUnitWriteDao gameUnitWriteDao;

    private final NpcService npcService;

    private final NpcAiKindService npcAiKindService;

    private final RobotPathRuntimeService robotPathRuntimeService;

    @Inject
    public BattleAiNodeDeps(GameUnitQueryService gameUnitQueryService, AIConfigService aiConfigService,
        HeroAutoAttackService heroAutoAttackService,
        CampRelationService campRelationService, HeroService heroService,
        GameUnitWriteDao gameUnitWriteDao, NpcService npcService,
        NpcAiKindService npcAiKindService, RobotPathRuntimeService robotPathRuntimeService) {
        this.gameUnitQueryService = gameUnitQueryService;
        this.aiConfigService = aiConfigService;
        this.heroAutoAttackService = heroAutoAttackService;
        this.campRelationService = campRelationService;
        this.heroService = heroService;
        this.gameUnitWriteDao = gameUnitWriteDao;
        this.npcService = npcService;
        this.npcAiKindService = npcAiKindService;
        this.robotPathRuntimeService = robotPathRuntimeService;
    }
}
