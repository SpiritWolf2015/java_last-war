package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.ai.BehaviorTree;
import com.gzc.just.play.last.war.sceneserver.ai.SelectorNode;
import com.gzc.just.play.last.war.sceneserver.ai.SequenceNode;
import com.gzc.just.play.last.war.sceneserver.ai.robot.BattleAiNodeDeps;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAcquireTargetAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConsts;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAlwaysCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAutoAttackAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAutoAttackingCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHasLockedTargetCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHasTargetCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotIdleAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotInAttackRangeCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotMoveByPathAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotMoveToLockedTargetAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotNoEnemyCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotPrepareSkillCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSelfHPLowerCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillHasCostCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillInDistCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillNotCdCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillOutDistCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotTransHomeAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotUseSkillAction;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * Hero 机器人行为树工厂：优先复用配置树，缺失时退回 Java 侧兜底战斗决策树。
 */
@BattleScope
public class RobotHeroBehaviorTreeService implements InBattleService {

    /** 阵营关系判定服务，由编译期图注入。 */
    private final CampRelationService campRelationService;

    /** 战斗类型协议转换服务，由编译期图注入。 */
    private final BattleTypeService battleTypeService;
    @Inject
        public RobotHeroBehaviorTreeService(GameUnitQueryService gameUnitQueryService, HeroService heroService,
        BattleAiNodeDeps deps, BattleTypeService battleTypeService, CampRelationService campRelationService) {
        this.campRelationService = campRelationService;
        this.battleTypeService = battleTypeService;
        this.gameUnitQueryService = gameUnitQueryService;
        this.heroService = heroService;
        this.aiNodeDeps = deps;
    }
    private final GameUnitQueryService gameUnitQueryService;

    private final HeroService heroService;

    private final BattleAiNodeDeps aiNodeDeps;

        /**
     * 索敌半径系数，单位是【米】；使用方按 C++ 语义换算成世界单位：radius = factor * 100。
     * 真值来自 C++ conf/CSBattleMgr/RobotAICfg.xml 中 n32FunctionID=80025（CSSBTreeCon_HasTarget）
     * 的 8 处 n32Value，全部为 20,<类型>（即 20 米 = 2000 世界单位），无一处为 1。
     */
    public BehaviorTree createForHero(GameUnit heroUnit) {
        if (heroUnit == null) {
            throw new IllegalArgumentException("heroUnit is null");
        }

        // 配置驱动仅对 AI 玩家生效，避免单测或普通玩家被外部 RobotAICfg 污染。
        BattleIdentityAccess identity = heroUnit.getBattleSession();
        BattleConfigLookup config = heroUnit.getBattleSession();
        if (identity != null && config != null) {
            if (heroUnit instanceof Hero hero && heroService.isAiControlled(hero)) {
                // 对齐 C++ SSHero::ResetAI()：根据战斗类型选择 AI 类型
                int aiType = resolveAiTypeFromBattle(identity);
                                BehaviorTree cfgTree = config.getRobotAiConfig().tryBuildBehaviorTreeForHero(heroUnit,
                    aiType, aiNodeDeps);
                if (cfgTree != null) {
                    return cfgTree;
                }
            }
        }

        // 对齐当前 Java 组合节点语义：每个分支只产出一个动作，fallback 树显式补入
        // "技能准备 / 切目标 / 追击 / 撤退 / 普攻续打"高频战斗链，避免只剩最小跑通版。
        SelectorNode root = new SelectorNode("HeroRobotRoot");
        root.addChild(createTransHomeRetreatBranch());
        root.addChild(createMoveByPathRetreatBranch());
        root.addChild(createDirectUseSkillBranch());
        root.addChild(createRetargetUseSkillBranch());
        root.addChild(createRetargetSkillChaseBranch());
        root.addChild(createLockedSkillChaseBranch());
        root.addChild(createContinueAutoAttackBranch());
        root.addChild(createRetargetNormalAttackBranch());
        root.addChild(createRetargetNormalAttackChaseBranch());
        root.addChild(createLockedNormalAttackBranch());
        root.addChild(createLockedNormalAttackChaseBranch());
        root.addChild(createAcquireTargetBranch());
        root.addChild(new RobotIdleAction("Idle"));

        BehaviorTree tree = new BehaviorTree("HeroRobotBT", heroUnit, root);
        tree.initialize();
        return tree;
    }

    /**
     * 对齐 C++ SSHero::ResetAI()：根据战斗类型选择 AI 类型
     *
     * C++ 逻辑：
     * - Free/Room 模式 → eRobotAIType_PvE (1)
     * - Match 模式 → eRobotAIType_Match (2)
     * - Guide 模式 → eRobotAIType_Guide (0)
     */
    private int resolveAiTypeFromBattle(BattleIdentityAccess session) {
        if (session == null) {
            return RobotAiConsts.AI_TYPE_MATCH; // 默认 Match AI
        }

        BattleInfo battleInfo = session.getBattleInfo();
        if (battleInfo == null) {
            return RobotAiConsts.AI_TYPE_MATCH; // 默认 Match AI
        }

        SceneBattleType battleType = battleInfo.getBattleType();
        if (battleType == null) {
            return RobotAiConsts.AI_TYPE_MATCH; // 默认 Match AI
        }

        return battleTypeService.toRobotAiType(battleType);
    }

    private SequenceNode createTransHomeRetreatBranch() {
        SequenceNode retreat = new SequenceNode("RetreatTransHome");
        retreat.addChild(new RobotSelfHPLowerCondition("LowHpForTransHome", RobotAiConsts.RETREAT_HP_THRESHOLD));
        retreat.addChild(new RobotNoEnemyCondition("NoEnemyForTransHome",
            RobotAiConsts.DEFAULT_SCAN_RADIUS_FACTOR, aiNodeDeps));
        retreat.addChild(new RobotTransHomeAction("TransHome", aiNodeDeps));
        return retreat;
    }

    private SequenceNode createMoveByPathRetreatBranch() {
        SequenceNode retreat = new SequenceNode("RetreatMoveByPath");
        retreat.addChild(new RobotSelfHPLowerCondition("LowHpForMoveByPath", RobotAiConsts.RETREAT_HP_THRESHOLD));
        retreat.addChild(new RobotMoveByPathAction("MoveByPath", 2, aiNodeDeps));
        return retreat;
    }

    private SequenceNode createDirectUseSkillBranch() {
        SequenceNode useSkill = new SequenceNode("UseSkill");
        useSkill.addChild(new RobotPrepareSkillCondition("PrepareSkill", aiNodeDeps));
        useSkill.addChild(new RobotSkillNotCdCondition("SkillNotCD", aiNodeDeps));
        useSkill.addChild(new RobotSkillHasCostCondition("SkillHasCost", aiNodeDeps));
        useSkill.addChild(new RobotSkillInDistCondition("SkillInDist", aiNodeDeps));
        useSkill.addChild(new RobotUseSkillAction("UseSkill", 2, aiNodeDeps));
        return useSkill;
    }

    private SequenceNode createRetargetUseSkillBranch() {
        SequenceNode useSkill = new SequenceNode("RetargetUseSkill");
        useSkill.addChild(new RobotPrepareSkillCondition("PrepareSkillRetarget", aiNodeDeps));
        useSkill.addChild(new RobotSkillNotCdCondition("SkillNotCDRetarget", aiNodeDeps));
        useSkill.addChild(new RobotSkillHasCostCondition("SkillHasCostRetarget", aiNodeDeps));
        useSkill.addChild(
            new RobotHasTargetCondition("HasTargetForSkill",
                RobotAiConsts.DEFAULT_SCAN_RADIUS_FACTOR, RobotAiConsts.ENEMY_HERO_TARGET_TYPE, aiNodeDeps));
        useSkill.addChild(new RobotSkillInDistCondition("SkillInDistRetarget", aiNodeDeps));
        useSkill.addChild(new RobotUseSkillAction("UseSkillRetarget", 2, aiNodeDeps));
        return useSkill;
    }

    private SequenceNode createRetargetSkillChaseBranch() {
        SequenceNode chase = new SequenceNode("RetargetSkillChase");
        chase.addChild(new RobotPrepareSkillCondition("PrepareSkillForChase", aiNodeDeps));
        chase.addChild(new RobotSkillNotCdCondition("SkillNotCDForChase", aiNodeDeps));
        chase.addChild(new RobotSkillHasCostCondition("SkillHasCostForChase", aiNodeDeps));
        chase.addChild(
            new RobotHasTargetCondition("HasTargetForSkillChase",
                RobotAiConsts.DEFAULT_SCAN_RADIUS_FACTOR, RobotAiConsts.ENEMY_HERO_TARGET_TYPE, aiNodeDeps));
        chase.addChild(new RobotSkillOutDistCondition("SkillOutDist", 0, aiNodeDeps));
        chase.addChild(new RobotMoveToLockedTargetAction("MoveToSkillTarget", aiNodeDeps));
        return chase;
    }

    private SequenceNode createLockedSkillChaseBranch() {
        SequenceNode chase = new SequenceNode("LockedSkillChase");
        chase.addChild(new RobotPrepareSkillCondition("PrepareSkillForLockedChase", aiNodeDeps));
        chase.addChild(new RobotSkillNotCdCondition("SkillNotCDForLockedChase", aiNodeDeps));
        chase.addChild(new RobotSkillHasCostCondition("SkillHasCostForLockedChase", aiNodeDeps));
        chase.addChild(new RobotHasLockedTargetCondition("HasLockedTargetForSkillChase", aiNodeDeps));
        chase.addChild(new RobotSkillOutDistCondition("SkillOutDistLocked", 0, aiNodeDeps));
        chase.addChild(new RobotMoveToLockedTargetAction("MoveToLockedSkillTarget", aiNodeDeps));
        return chase;
    }

    private SequenceNode createContinueAutoAttackBranch() {
        SequenceNode branch = new SequenceNode("ContinueAutoAttack");
        branch.addChild(new RobotAutoAttackingCondition("AutoAttacking", aiNodeDeps));
        branch.addChild(new RobotAutoAttackAction("NormalAttackWhileAutoAttacking", aiNodeDeps));
        return branch;
    }

    private SequenceNode createRetargetNormalAttackBranch() {
        SequenceNode attack = new SequenceNode("RetargetNormalAttack");
        attack.addChild(
            new RobotHasTargetCondition("HasTargetForAttack",
                RobotAiConsts.DEFAULT_SCAN_RADIUS_FACTOR, RobotAiConsts.ENEMY_HERO_TARGET_TYPE, aiNodeDeps));
        attack.addChild(new RobotInAttackRangeCondition("InAttackRangeRetarget", aiNodeDeps));
        attack.addChild(new RobotAutoAttackAction("NormalAttackRetarget", aiNodeDeps));
        return attack;
    }

    private SequenceNode createRetargetNormalAttackChaseBranch() {
        SequenceNode chase = new SequenceNode("RetargetNormalAttackChase");
        chase.addChild(
            new RobotHasTargetCondition("HasTargetForAttackChase",
                RobotAiConsts.DEFAULT_SCAN_RADIUS_FACTOR, RobotAiConsts.ENEMY_HERO_TARGET_TYPE, aiNodeDeps));
        chase.addChild(new RobotSkillOutDistCondition("NormalAttackOutDistRetarget", 1, aiNodeDeps));
        chase.addChild(new RobotMoveToLockedTargetAction("MoveToNormalAttackTarget", aiNodeDeps));
        return chase;
    }

    private SequenceNode createLockedNormalAttackBranch() {
        SequenceNode attack = new SequenceNode("LockedNormalAttack");
        attack.addChild(new RobotHasLockedTargetCondition("HasLockedTargetForAttack", aiNodeDeps));
        attack.addChild(new RobotInAttackRangeCondition("InAttackRangeLocked", aiNodeDeps));
        attack.addChild(new RobotAutoAttackAction("NormalAttackLocked", aiNodeDeps));
        return attack;
    }

    private SequenceNode createLockedNormalAttackChaseBranch() {
        SequenceNode chase = new SequenceNode("LockedNormalAttackChase");
        chase.addChild(new RobotHasLockedTargetCondition("HasLockedTargetForAttackChase", aiNodeDeps));
        chase.addChild(new RobotSkillOutDistCondition("NormalAttackOutDistLocked", 1, aiNodeDeps));
        chase.addChild(new RobotMoveToLockedTargetAction("MoveToLockedAttackTarget", aiNodeDeps));
        return chase;
    }

    private SequenceNode createAcquireTargetBranch() {
        SequenceNode acquireTarget = new SequenceNode("AcquireTarget");
        acquireTarget.addChild(new RobotAlwaysCondition("AlwaysAcquire"));
        acquireTarget.addChild(new RobotAcquireTargetAction("AcquireTarget", aiNodeDeps, campRelationService));
        return acquireTarget;
    }
}
