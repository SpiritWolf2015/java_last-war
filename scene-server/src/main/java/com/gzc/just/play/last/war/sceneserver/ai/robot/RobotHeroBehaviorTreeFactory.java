package com.gzc.just.play.last.war.sceneserver.ai.robot;


import com.gzc.just.play.last.war.sceneserver.ai.BehaviorTree;
import com.gzc.just.play.last.war.sceneserver.ai.SelectorNode;
import com.gzc.just.play.last.war.sceneserver.ai.SequenceNode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * Hero 机器人行为树工厂：输出 GCToSS 输入消息，复用玩家输入执行链路。
 */
public final class RobotHeroBehaviorTreeFactory {

    private RobotHeroBehaviorTreeFactory() {
    }

    public static BehaviorTree createForHero(GameUnit heroUnit) {
        if (heroUnit == null) {
            throw new IllegalArgumentException("heroUnit is null");
        }

        // 配置驱动只对“AI 玩家”生效：避免非 AI（尤其是单测）被外部 RobotAICfg 影响。
        // 对齐 RobotAiSystem：仅当 player 被标记为 AI 才会在 battle tick 内驱动该行为树。
        var session = RobotBtUtil.sessionOf(heroUnit);
        if (session != null) {
            Long playerGuid = session.resolvePlayerGuidByHeroObjGuid(heroUnit.getObjectId());
            if (playerGuid != null && playerGuid > 0 && session.isPlayerAi(playerGuid)) {
                BehaviorTree cfgTree = RobotAiConfigManager.getInstance().tryBuildBehaviorTreeForHero(heroUnit);
                if (cfgTree != null) {
                    return cfgTree;
                }
            }
        }


        // Root: Selector( CombatSequence, Idle )
        SelectorNode root = new SelectorNode("HeroRobotRoot");

        SequenceNode combat = new SequenceNode("Combat");
        combat.addChild(new RobotAcquireTargetAction("AcquireTarget"));

        SelectorNode combatSelector = new SelectorNode("CombatSelector");

        // 优先尝试释放技能（对齐 C++：PrepareSkill -> SkillNotCD -> SkillHasCost -> SkillInDist -> UseSkill）。
        SequenceNode useSkill = new SequenceNode("UseSkill");
        useSkill.addChild(new RobotPrepareSkillCondition("PrepareSkill"));
        useSkill.addChild(new RobotSkillNotCdCondition("SkillNotCD"));
        useSkill.addChild(new com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillHasCostCondition("SkillHasCost"));

        useSkill.addChild(new RobotSkillInDistCondition("SkillInDist"));

        useSkill.addChild(new RobotStopMoveAction("StopMoveBeforeSkill"));
        // hardcoded 树默认对敌（对齐 C++ 大多数战斗配置）
        useSkill.addChild(new RobotUseSkillAction("UseSkill", 2));

        SequenceNode inRange = new SequenceNode("InRange");
        inRange.addChild(new RobotInAttackRangeCondition("InAttackRange"));
        inRange.addChild(new RobotStopMoveAction("StopMove"));
        inRange.addChild(new RobotAutoAttackAction("AutoAttack"));

        combatSelector.addChild(useSkill);
        combatSelector.addChild(inRange);
        combatSelector.addChild(new RobotMoveToLockedTargetAction("MoveToTarget"));


        combat.addChild(combatSelector);

        root.addChild(combat);
        root.addChild(new RobotIdleAction("Idle"));

        BehaviorTree tree = new BehaviorTree("HeroRobotBT", heroUnit, root);
        tree.initialize();
        return tree;
    }
}
