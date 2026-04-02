package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.BehaviorTree;
import com.gzc.just.play.last.war.sceneserver.ai.SelectorNode;
import com.gzc.just.play.last.war.sceneserver.ai.SequenceNode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * Hero 鏈哄櫒浜鸿涓烘爲宸ュ巶锛氳緭鍑?GCToSS 杈撳叆娑堟伅锛屽鐢ㄧ帺瀹惰緭鍏ユ墽琛岄摼璺€?
 */
public final class RobotHeroBehaviorTreeFactory {

    private RobotHeroBehaviorTreeFactory() {
    }

    public static BehaviorTree createForHero(GameUnit heroUnit) {
        if (heroUnit == null) {
            throw new IllegalArgumentException("heroUnit is null");
        }

        // 閰嶇疆椹卞姩鍙鈥淎I 鐜╁鈥濈敓鏁堬細閬垮厤闈?AI锛堝挨鍏舵槸鍗曟祴锛夎澶栭儴 RobotAICfg 褰卞搷銆?
        // 瀵归綈 RobotAiSystem锛氫粎褰?player 琚爣璁颁负 AI 鎵嶄細鍦?battle tick 鍐呴┍鍔ㄨ琛屼负鏍戙€?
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

        // 瀵归綈褰撳墠 Java 缁勫悎鑺傜偣璇箟锛?
        // - 姣忎釜澶嶅悎鑺傜偣鏈疆鍙骇鍑轰竴涓姩浣?
        // - 閬垮厤鍦ㄥ悓涓€ selector 涓嬬洿鎺ュ苟鎺掑涓?action锛屽惁鍒欎細钀藉埌 C++ 鐨勨€滄渶鍚?action 浣滀负 fallback鈥濊涔?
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
