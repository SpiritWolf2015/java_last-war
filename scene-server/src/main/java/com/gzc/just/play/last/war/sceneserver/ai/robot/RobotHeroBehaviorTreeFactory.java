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

        // 对齐当前 Java 组合节点语义：
        // - 每个复合节点本轮只产出一个动作
        // - 避免在同一 selector 下直接并排多个 action，否则会落到 C++ 的“最后 action 作为 fallback”语义
        SelectorNode root = new SelectorNode("HeroRobotRoot");

        SequenceNode useSkill = new SequenceNode("UseSkill");
        useSkill.addChild(new RobotPrepareSkillCondition("PrepareSkill"));
        useSkill.addChild(new RobotSkillNotCdCondition("SkillNotCD"));
        useSkill.addChild(new RobotSkillHasCostCondition("SkillHasCost"));
        useSkill.addChild(new RobotSkillInDistCondition("SkillInDist"));
        useSkill.addChild(new RobotUseSkillAction("UseSkill", 2));

        SequenceNode inRange = new SequenceNode("InRange");
        inRange.addChild(new RobotInAttackRangeCondition("InAttackRange"));
        inRange.addChild(new RobotAutoAttackAction("AutoAttack"));

        SequenceNode moveToTarget = new SequenceNode("MoveToTarget");
        moveToTarget.addChild(new RobotHasLockedTargetCondition("HasLockedTarget"));
        moveToTarget.addChild(new RobotMoveToLockedTargetAction("MoveToTarget"));

        SequenceNode acquireTarget = new SequenceNode("AcquireTarget");
        acquireTarget.addChild(new RobotAlwaysCondition("AlwaysAcquire"));
        acquireTarget.addChild(new RobotAcquireTargetAction("AcquireTarget"));

        root.addChild(useSkill);
        root.addChild(inRange);
        root.addChild(moveToTarget);
        root.addChild(acquireTarget);
        root.addChild(new RobotIdleAction("Idle"));

        BehaviorTree tree = new BehaviorTree("HeroRobotBT", heroUnit, root);
        tree.initialize();
        return tree;
    }
}
