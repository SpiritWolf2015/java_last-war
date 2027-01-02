package com.gzc.just.play.last.war.sceneserver.ai.robot;

import javax.inject.Inject;

import lombok.Getter;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.AiConfigFactory;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroAutoAttackAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroAutoAttackService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroService;
import com.gzc.just.play.last.war.sceneserver.battle.system.RobotPathRuntimeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.NpcAccess;
import com.gzc.just.play.last.war.sceneserver.process.NpcAiKindService;

/**
 * 本场机器人行为树节点的依赖集合：由图构造为战斗级单例，经配置管理器传入每个节点。
 *
 * <p>节点按配置为每机器人动态创建，不能由图直接构造；本承载者把节点原本手工 new 的
 * 无状态 service 收口为本场唯一实例，避免跨战斗共享与进程级配置管理器持有战斗态。
 */
@Getter
@BattleScope
public final class BattleAiNodeDeps implements InBattleService {
    private final GameUnitQueryService gameUnitQueryService;

    private final AiConfigFactory aiConfigFactory;

    private final HeroAutoAttackAccess heroAutoAttackService;

    private final CampRelationService campRelationService;

    private final HeroService heroService;

    private final GameUnitWriteDao gameUnitWriteDao;

    private final NpcAccess npcService;

    private final NpcAiKindService npcAiKindService;

    private final RobotPathRuntimeService robotPathRuntimeService;

    private final BattleConfigLookup configLookup;

    @Inject
    public BattleAiNodeDeps(GameUnitQueryService gameUnitQueryService, AiConfigFactory aiConfigFactory,
        HeroAutoAttackService heroAutoAttackService,
        CampRelationService campRelationService, HeroService heroService,
        GameUnitWriteDao gameUnitWriteDao, NpcAccess npcService,
        NpcAiKindService npcAiKindService, RobotPathRuntimeService robotPathRuntimeService,
        BattleConfigLookup configLookup) {
        this.gameUnitQueryService = gameUnitQueryService;
        this.aiConfigFactory = aiConfigFactory;
        this.heroAutoAttackService = heroAutoAttackService;
        this.campRelationService = campRelationService;
        this.heroService = heroService;
        this.gameUnitWriteDao = gameUnitWriteDao;
        this.npcService = npcService;
        this.npcAiKindService = npcAiKindService;
        this.robotPathRuntimeService = robotPathRuntimeService;
        this.configLookup = configLookup;
    }
}
