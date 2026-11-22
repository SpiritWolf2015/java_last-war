package com.gzc.just.play.last.war.centralserver.config.cs;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.w3c.dom.Element;

import com.gzc.just.play.last.war.common.config.cs.CfgXml;
import com.gzc.just.play.last.war.common.config.cs.SEffectInfo;
import com.gzc.just.play.last.war.common.config.cs.SPassiveEffectCfg;
import com.gzc.just.play.last.war.common.config.cs.SPassiveSkillCfg;
import com.gzc.just.play.last.war.common.config.cs.SSNewSkillCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelAccountCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelBaseCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelBufCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelEmitCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelLeadingCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelLinkCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelMoveCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelPurificationCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelRangeCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelSwitchCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModuleSummonCfg;

/**
 * CentralServer 侧技能类配置（移植 C++ CSCfgMgr 中 NewSkill 与 SkillModel 的加载）。
 *
 * 共 15 张表：SkillCfg_manager（技能本体）+ 10 个技能模型 +
 * SkillCfg_passitive + 三种被动效果（bloodseek / rebound / relive）。
 * 所有表的 info 主键都是属性 un32ID，根元素名与文件名一致。
 */
@Component("csSkillCfgManager")
public class CsSkillCfgManager {

    private static final Logger LOGGER = LoggerFactory.getLogger(CsSkillCfgManager.class);

    private static final String DIR = "CSBattleMgr/NewSkill/";

    /** C++ ESkillEffectType（FBAll_Const.h:2283） */
    public static final int TYPE_NONE = 0;

    public static final int TYPE_CACULATE = 1;

    public static final int TYPE_EMIT = 2;

    public static final int TYPE_RANGE = 3;

    public static final int TYPE_LEADING = 4;

    public static final int TYPE_SUMMON = 5;

    public static final int TYPE_MOVE = 6;

    public static final int TYPE_SWITCH = 7;

    public static final int TYPE_PURIFICATION = 8;

    public static final int TYPE_LINK = 9;

    public static final int TYPE_BUF = 10;

    private final Map<Integer, SSNewSkillCfg> newSkillCfgMap = new LinkedHashMap<>();

    private final Map<Integer, SSkillModelAccountCfg> accountCfgMap = new LinkedHashMap<>();

    private final Map<Integer, SSkillModelLeadingCfg> leadingCfgMap = new LinkedHashMap<>();

    private final Map<Integer, SSkillModelEmitCfg> emitCfgMap = new LinkedHashMap<>();

    private final Map<Integer, SSkillModelRangeCfg> rangeCfgMap = new LinkedHashMap<>();

    private final Map<Integer, SSkillModelBufCfg> bufCfgMap = new LinkedHashMap<>();

    private final Map<Integer, SSkillModuleSummonCfg> summonCfgMap = new LinkedHashMap<>();

    private final Map<Integer, SSkillModelMoveCfg> moveCfgMap = new LinkedHashMap<>();

    private final Map<Integer, SSkillModelSwitchCfg> switchCfgMap = new LinkedHashMap<>();

    private final Map<Integer, SSkillModelPurificationCfg> purificationCfgMap = new LinkedHashMap<>();

    private final Map<Integer, SSkillModelLinkCfg> linkCfgMap = new LinkedHashMap<>();

    private final Map<Integer, SPassiveSkillCfg> passiveSkillCfgMap = new LinkedHashMap<>();

    private final Map<Integer, SPassiveEffectCfg> bloodSeekCfgMap = new LinkedHashMap<>();

    private final Map<Integer, SPassiveEffectCfg> reboundCfgMap = new LinkedHashMap<>();

    private final Map<Integer, SPassiveEffectCfg> reliveCfgMap = new LinkedHashMap<>();

    @PostConstruct
    public void init() {
        loadNewSkillCfg();
        loadAccountCfg();
        loadLeadingCfg();
        loadEmitCfg();
        loadRangeCfg();
        loadBufCfg();
        loadSummonCfg();
        loadMoveCfg();
        loadSwitchCfg();
        loadPurificationCfg();
        loadLinkCfg();
        loadPassiveSkillCfg();
        loadBloodSeekCfg();
        loadReboundCfg();
        loadReliveCfg();
        LOGGER.info(
            "[CsSkillCfgManager] loaded skill={} model(acc={} lead={} emit={} range={} buf={} summon={} move={} switch={} pur={} link={}) passive={} effect(blood={} rebound={} relive={})",
            newSkillCfgMap.size(), accountCfgMap.size(), leadingCfgMap.size(), emitCfgMap.size(),
            rangeCfgMap.size(), bufCfgMap.size(), summonCfgMap.size(), moveCfgMap.size(),
            switchCfgMap.size(), purificationCfgMap.size(), linkCfgMap.size(),
            passiveSkillCfgMap.size(), bloodSeekCfgMap.size(), reboundCfgMap.size(), reliveCfgMap.size());
    }

    public Map<Integer, SSNewSkillCfg> getNewSkillCfgMap() {
        return newSkillCfgMap;
    }

    public Map<Integer, SSkillModelAccountCfg> getAccountCfgMap() {
        return accountCfgMap;
    }

    public Map<Integer, SSkillModelLeadingCfg> getLeadingCfgMap() {
        return leadingCfgMap;
    }

    public Map<Integer, SSkillModelEmitCfg> getEmitCfgMap() {
        return emitCfgMap;
    }

    public Map<Integer, SSkillModelRangeCfg> getRangeCfgMap() {
        return rangeCfgMap;
    }

    public Map<Integer, SSkillModelBufCfg> getBufCfgMap() {
        return bufCfgMap;
    }

    public Map<Integer, SSkillModuleSummonCfg> getSummonCfgMap() {
        return summonCfgMap;
    }

    public Map<Integer, SSkillModelMoveCfg> getMoveCfgMap() {
        return moveCfgMap;
    }

    public Map<Integer, SSkillModelSwitchCfg> getSwitchCfgMap() {
        return switchCfgMap;
    }

    public Map<Integer, SSkillModelPurificationCfg> getPurificationCfgMap() {
        return purificationCfgMap;
    }

    public Map<Integer, SSkillModelLinkCfg> getLinkCfgMap() {
        return linkCfgMap;
    }

    public Map<Integer, SPassiveSkillCfg> getPassiveSkillCfgMap() {
        return passiveSkillCfgMap;
    }

    public Map<Integer, SPassiveEffectCfg> getBloodSeekCfgMap() {
        return bloodSeekCfgMap;
    }

    public Map<Integer, SPassiveEffectCfg> getReboundCfgMap() {
        return reboundCfgMap;
    }

    public Map<Integer, SPassiveEffectCfg> getReliveCfgMap() {
        return reliveCfgMap;
    }

    // -------------------------------------------------------------- 各表加载

    private void loadNewSkillCfg() {
        for (Element info : infosOf("SkillCfg_manager")) {
            int id = CfgXml.attrIntOf(info, "un32ID", 0);
            if (id == 0) {
                continue;
            }
            SSNewSkillCfg cfg = new SSNewSkillCfg();
            cfg.skillID = id;
            cfg.skillType = CfgXml.intOf(info, "SkillType", 0);
            cfg.upgradeLevel = CfgXml.intOf(info, "n32UpgradeLevel", 0);
            cfg.ifNomalAttack = CfgXml.boolOf(info, "bIfNormalAttack", false);
            cfg.isConsumeSkill = CfgXml.boolOf(info, "bIsConsumeSkill", false);
            cfg.releaseWay = CfgXml.intOf(info, "eReleaseWay", 0);
            cfg.useMP = CfgXml.intOf(info, "n32UseMP", 0);
            cfg.useHP = CfgXml.intOf(info, "n32UseHP", 0);
            cfg.useCP = CfgXml.intOf(info, "n32UseCP", 0) * 1000;
            cfg.prepareMilsec = CfgXml.intOf(info, "n32PrepareTime", 0);
            cfg.releaseMilsec = CfgXml.intOf(info, "n32ReleaseTime", 0);
            cfg.skillLastTime = CfgXml.intOf(info, "n32SkillLastTime", 0);
            cfg.coolDown = CfgXml.intOf(info, "n32CoolDown", 0);
            cfg.releaseDist = CfgXml.floatOf(info, "n32ReleaseDistance", 0f);
            cfg.useWay = CfgXml.intOf(info, "eUseWay", 0);
            cfg.triggerRate = CfgXml.intOf(info, "n32TriggerRate", 0);
            cfg.ifAffectBuilding = CfgXml.boolOf(info, "bIfAffectBuilding", false);
            cfg.ifAffectHero = CfgXml.boolOf(info, "bIfAffectHero", false);
            cfg.ifAffectMonster = CfgXml.boolOf(info, "bIfAffectMonster", false);
            cfg.ifCheckTarState = CfgXml.boolOf(info, "bIsCheckTargetSta", false);
            cfg.skillTargetCate = CfgXml.intOf(info, "eTargetType", 0);
            cfg.ifImpact = CfgXml.boolOf(info, "bIsInstant", false);
            SkillEventParser.parse(CfgXml.textOf(info, "EventID", ""), cfg.skillModelList);
            newSkillCfgMap.put(id, cfg);
        }
        requireNotEmpty(newSkillCfgMap, "SkillCfg_manager.xml");
    }

    private void loadAccountCfg() {
        for (Element info : infosOf("SkillCfg_account")) {
            int id = CfgXml.attrIntOf(info, "un32ID", 0);
            if (id == 0) {
                continue;
            }
            SSkillModelAccountCfg cfg = new SSkillModelAccountCfg();
            fillBase(info, cfg, TYPE_CACULATE, "eTargetType", "n32EventID");
            fillEffectInfo(info, cfg.effectInfo);
            accountCfgMap.put(id, cfg);
        }
        requireNotEmpty(accountCfgMap, "SkillCfg_account.xml");
    }

    private void loadLeadingCfg() {
        for (Element info : infosOf("SkillCfg_leading")) {
            int id = CfgXml.attrIntOf(info, "un32ID", 0);
            if (id == 0) {
                continue;
            }
            SSkillModelLeadingCfg cfg = new SSkillModelLeadingCfg();
            fillBase(info, cfg, TYPE_LEADING, "eTargetType", "EventID");
            cfg.leadingTime = CfgXml.intOf(info, "eLeadingTime", 0);
            cfg.isCheckTargetSta = CfgXml.boolOf(info, "bIsCheckTargetSta", false);
            leadingCfgMap.put(id, cfg);
        }
        requireNotEmpty(leadingCfgMap, "SkillCfg_leading.xml");
    }

    private void loadEmitCfg() {
        for (Element info : infosOf("SkillCfg_emit")) {
            int id = CfgXml.attrIntOf(info, "un32ID", 0);
            if (id == 0) {
                continue;
            }
            SSkillModelEmitCfg cfg = new SSkillModelEmitCfg();
            // emit 表的目标类型键名为 EmitTarget
            fillBase(info, cfg, TYPE_EMIT, "EmitTarget", "EventID");
            cfg.emitType = CfgXml.intOf(info, "EmitType", 0);
            cfg.projFlySpeed = CfgXml.intOf(info, "FlySpeed", 0);
            cfg.flyPar1 = CfgXml.intOf(info, "FlyPar1", 0);
            cfg.flyPar2 = CfgXml.intOf(info, "FlyPar2", 0);
            cfg.flyPar3 = CfgXml.intOf(info, "FlyPar3", 0);
            cfg.isPenetrate = CfgXml.boolOf(info, "bIsPenetrate", false);
            cfg.projectileLifeTime = CfgXml.intOf(info, "eLifeTime", 0);
            cfg.projectileCollideRadius = CfgXml.intOf(info, "eCollideRadius", 0);
            cfg.projectileNum = CfgXml.intOf(info, "n32ProjectileNum", 0);
            cfg.projectileAngle = CfgXml.intOf(info, "n32ProjEmitInter", 0);
            emitCfgMap.put(id, cfg);
        }
        requireNotEmpty(emitCfgMap, "SkillCfg_emit.xml");
    }

    private void loadRangeCfg() {
        for (Element info : infosOf("SkillCfg_area")) {
            int id = CfgXml.attrIntOf(info, "un32ID", 0);
            if (id == 0) {
                continue;
            }
            SSkillModelRangeCfg cfg = new SSkillModelRangeCfg();
            fillBase(info, cfg, TYPE_RANGE, "eTargetType", "EventID");
            cfg.useMp = CfgXml.intOf(info, "n32UseMP", 0);
            cfg.useHp = CfgXml.intOf(info, "n32UseHP", 0);
            cfg.useCP = CfgXml.intOf(info, "n32UseCP", 0);
            cfg.skillAOECate = CfgXml.intOf(info, "eAoeType", 0);
            cfg.rangeInterval = CfgXml.intOf(info, "n32RangeInterval", 0);
            cfg.rangeTimes = CfgXml.intOf(info, "n32RangeTimes", 0);
            cfg.skillShapeType = CfgXml.intOf(info, "n32Range", 0);
            cfg.rangePar1 = CfgXml.intOf(info, "n32RangePar1", 0);
            cfg.rangePar2 = CfgXml.intOf(info, "n32RangePar2", 0);
            cfg.maxEffectObj = CfgXml.intOf(info, "n32EffectObjNum", 0);
            cfg.lifeTime = CfgXml.intOf(info, "eLifeTime", 0);
            cfg.releaseDist = CfgXml.intOf(info, "n32ReleaseDistance", 0);
            cfg.attackEffect = CfgXml.textOf(info, "attackEffect", "");
            cfg.ifHasEffect = !cfg.attackEffect.isEmpty();
            cfg.releaseTimeDelay = CfgXml.intOf(info, "n32ReleaseTimeDelay", 0);
            rangeCfgMap.put(id, cfg);
        }
        requireNotEmpty(rangeCfgMap, "SkillCfg_area.xml");
    }

    private void loadBufCfg() {
        for (Element info : infosOf("SkillCfg_buff")) {
            int id = CfgXml.attrIntOf(info, "un32ID", 0);
            if (id == 0) {
                continue;
            }
            SSkillModelBufCfg cfg = new SSkillModelBufCfg();
            fillBase(info, cfg, TYPE_BUF, "eTargetType", "EventID");
            cfg.buffTarget = CfgXml.intOf(info, "eBuffTarget", 0);
            cfg.useMp = CfgXml.intOf(info, "n32UseMP", 0);
            cfg.useHp = CfgXml.intOf(info, "n32UseHP", 0);
            cfg.useCP = CfgXml.intOf(info, "n32UseCP", 0);
            cfg.buffType = CfgXml.intOf(info, "eBuffType", 0);
            cfg.effectLastTick = CfgXml.intOf(info, "eEffect0LastTick", 0);
            cfg.effectInterval = CfgXml.intOf(info, "eEffect0EffectInterval", 0);
            cfg.replaceType = CfgXml.intOf(info, "n32ReplaceType", 0);
            cfg.replaceTimes = CfgXml.intOf(info, "n32RepeatTimes", 0);
            cfg.rejectId = CfgXml.intOf(info, "n32RejectID", 0);
            cfg.replaceId = CfgXml.intOf(info, "n32ReplaceID", 0);
            cfg.ifClearAtDie = CfgXml.intOf(info, "bEffect0ClearWhenDie", 0) > 0;
            cfg.flyEffectID = CfgXml.intOf(info, "eFlyEffectID", 0);
            fillEffectInfo(info, cfg.effectInfo);
            SkillEventParser.parse(CfgXml.textOf(info, "StartEventID", ""), cfg.startModelList);
            SkillEventParser.parse(CfgXml.textOf(info, "IntervalEventID", ""), cfg.intervalModelList);
            SkillEventParser.parse(CfgXml.textOf(info, "EndEventID", ""), cfg.endModelList);
            bufCfgMap.put(id, cfg);
        }
        requireNotEmpty(bufCfgMap, "SkillCfg_buff.xml");
    }

    private void loadSummonCfg() {
        for (Element info : infosOf("SkillCfg_summon")) {
            int id = CfgXml.attrIntOf(info, "un32ID", 0);
            if (id == 0) {
                continue;
            }
            SSkillModuleSummonCfg cfg = new SSkillModuleSummonCfg();
            fillBase(info, cfg, TYPE_SUMMON, "eTargetType", "EventID");
            cfg.useMp = CfgXml.intOf(info, "n32UseMP", 0);
            cfg.useHp = CfgXml.intOf(info, "n32UseHP", 0);
            cfg.useCP = CfgXml.intOf(info, "n32UseCP", 0);
            cfg.summonType = CfgXml.intOf(info, "eSummonType", 0);
            cfg.summonWayType = CfgXml.intOf(info, "eSummonWayType", 0);
            int[] npcIds = CfgXml.intListOf(info, "summonID", cfg.npcId.length);
            System.arraycopy(npcIds, 0, cfg.npcId, 0, cfg.npcId.length);
            int[] nums = CfgXml.intListOf(info, "n32SummonNum", cfg.summonNum.length);
            System.arraycopy(nums, 0, cfg.summonNum, 0, cfg.summonNum.length);
            cfg.distance = CfgXml.intOf(info, "n32Distance", 0);
            cfg.lifeTime = CfgXml.intOf(info, "eLifeTime", 0);
            summonCfgMap.put(id, cfg);
        }
        requireNotEmpty(summonCfgMap, "SkillCfg_summon.xml");
    }

    private void loadMoveCfg() {
        for (Element info : infosOf("SkillCfg_move")) {
            int id = CfgXml.attrIntOf(info, "un32ID", 0);
            if (id == 0) {
                continue;
            }
            SSkillModelMoveCfg cfg = new SSkillModelMoveCfg();
            fillBase(info, cfg, TYPE_MOVE, "eTargetType", "EventID");
            cfg.useMP = CfgXml.intOf(info, "n32UseMP", 0);
            cfg.useHP = CfgXml.intOf(info, "n32UseHP", 0);
            cfg.useCP = CfgXml.intOf(info, "n32UseCP", 0);
            cfg.moveType = CfgXml.intOf(info, "eMoveType", 0);
            cfg.movedTargetType = CfgXml.intOf(info, "eMovedTarget", 0);
            cfg.moveToTargetType = CfgXml.intOf(info, "eMoveToTarget", 0);
            cfg.angle = CfgXml.intOf(info, "n32Angle", 0);
            cfg.distance = CfgXml.intOf(info, "n32Distance", 0);
            cfg.speed = CfgXml.intOf(info, "n32Speed", 0);
            moveCfgMap.put(id, cfg);
        }
        requireNotEmpty(moveCfgMap, "SkillCfg_move.xml");
    }

    private void loadSwitchCfg() {
        for (Element info : infosOf("SkillCfg_switch")) {
            int id = CfgXml.attrIntOf(info, "un32ID", 0);
            if (id == 0) {
                continue;
            }
            SSkillModelSwitchCfg cfg = new SSkillModelSwitchCfg();
            fillBase(info, cfg, TYPE_SWITCH, "eTargetType", "EventID");
            cfg.useMP = CfgXml.intOf(info, "n32UseMP", 0);
            cfg.useHP = CfgXml.intOf(info, "n32UseHP", 0);
            cfg.useCP = CfgXml.intOf(info, "n32UseCP", 0);
            int[] effects = CfgXml.intListOf(info, "PassEventID", cfg.passitiveEffectList.length);
            System.arraycopy(effects, 0, cfg.passitiveEffectList, 0, cfg.passitiveEffectList.length);
            switchCfgMap.put(id, cfg);
        }
        requireNotEmpty(switchCfgMap, "SkillCfg_switch.xml");
    }

    private void loadPurificationCfg() {
        for (Element info : infosOf("SkillCfg_purification")) {
            int id = CfgXml.attrIntOf(info, "un32ID", 0);
            if (id == 0) {
                continue;
            }
            SSkillModelPurificationCfg cfg = new SSkillModelPurificationCfg();
            fillBase(info, cfg, TYPE_PURIFICATION, "eTargetType", "EventID");
            cfg.useMP = CfgXml.intOf(info, "n32UseMP", 0);
            cfg.useHP = CfgXml.intOf(info, "n32UseHP", 0);
            cfg.useCP = CfgXml.intOf(info, "n32UseCP", 0);
            cfg.purType = CfgXml.intOf(info, "ePurifyWay", 0);
            cfg.maxNum = CfgXml.intOf(info, "n32PurifyMaxCount", 0);
            int[] params = CfgXml.intListOf(info, "ParameterList", cfg.purParameters.length);
            System.arraycopy(params, 0, cfg.purParameters, 0, cfg.purParameters.length);
            purificationCfgMap.put(id, cfg);
        }
        requireNotEmpty(purificationCfgMap, "SkillCfg_purification.xml");
    }

    private void loadLinkCfg() {
        for (Element info : infosOf("SkillCfg_links")) {
            int id = CfgXml.attrIntOf(info, "un32ID", 0);
            if (id == 0) {
                continue;
            }
            SSkillModelLinkCfg cfg = new SSkillModelLinkCfg();
            fillBase(info, cfg, TYPE_LINK, "eTargetType", "EventID");
            cfg.useMP = CfgXml.intOf(info, "n32UseMP", 0);
            cfg.useHP = CfgXml.intOf(info, "n32UseHP", 0);
            cfg.useCP = CfgXml.intOf(info, "n32UseCP", 0);
            cfg.ifCanBeBreak = CfgXml.boolOf(info, "bIsCanBeBreak", false);
            cfg.startPointType = CfgXml.intOf(info, "eStartingPoint", 0);
            cfg.ifMoveBreak = CfgXml.boolOf(info, "bIsMoveBreak", false);
            cfg.farthestDistance = CfgXml.intOf(info, "n32FarthestDistance", 0);
            cfg.lastTime = CfgXml.intOf(info, "n32LastTime", 0);
            SkillEventParser.parse(CfgXml.textOf(info, "BreakEventID", ""), cfg.breakModelList);
            SkillEventParser.parse(CfgXml.textOf(info, "TimeOverEventID", ""), cfg.finishModelList);
            linkCfgMap.put(id, cfg);
        }
        requireNotEmpty(linkCfgMap, "SkillCfg_links.xml");
    }

    private void loadPassiveSkillCfg() {
        for (Element info : infosOf("SkillCfg_passitive")) {
            int id = CfgXml.attrIntOf(info, "un32ID", 0);
            if (id == 0) {
                continue;
            }
            SPassiveSkillCfg cfg = new SPassiveSkillCfg();
            cfg.passiveSkillID = id;
            cfg.releaseWay = CfgXml.intOf(info, "eReleaseWay", 0);
            cfg.upgradeLevel = CfgXml.intOf(info, "n32UpgradeLevel", 0);
            cfg.useMP = CfgXml.intOf(info, "n32UseMP", 0);
            cfg.useHP = CfgXml.intOf(info, "n32UseHP", 0);
            cfg.useCP = CfgXml.intOf(info, "n32UseCP", 0);
            cfg.cooldown = CfgXml.intOf(info, "n32CoolDown", 0);
            int[] triggers = CfgXml.intListOf(info, "eTriggerWay", cfg.triggerType.length);
            System.arraycopy(triggers, 0, cfg.triggerType, 0, cfg.triggerType.length);
            cfg.triggerRate = CfgXml.intOf(info, "n32TriggerRate", 0);
            cfg.triggerInterval = CfgXml.intOf(info, "n32TriggerInterval", 0);
            cfg.ifAffectBuilding = CfgXml.boolOf(info, "bIfTriggerByBuilding", false);
            cfg.ifAffectHero = CfgXml.boolOf(info, "bIfTriggerByHero", false);
            cfg.ifAffectMonster = CfgXml.boolOf(info, "bIfTriggerByMonster", false);
            cfg.rangeType = CfgXml.intOf(info, "eEffectiveAttackWay", 0);
            cfg.passiveSkillTargetType = CfgXml.intOf(info, "eTargetType", 0);
            cfg.ifEffectOnDis = CfgXml.boolOf(info, "bIfRemoveWhenDie", false);
            int[] effects = CfgXml.intListOf(info, "PassitiveEventID", cfg.passitiveEffectList.length);
            System.arraycopy(effects, 0, cfg.passitiveEffectList, 0, cfg.passitiveEffectList.length);
            cfg.ifHasStartEffect = !"0".equals(CfgXml.textOf(info, "StartEffect", "0"));
            cfg.ifHasReleaseEffect = !"0".equals(CfgXml.textOf(info, "n32ReleaseAction", "0"))
                || !"0".equals(CfgXml.textOf(info, "n32ReleaseSound", "0"))
                || !"0".equals(CfgXml.textOf(info, "ReleaseEffect", "0"));
            cfg.ifSendColdDown = CfgXml.boolOf(info, "bIsShowColdDown", false);
            SkillEventParser.parse(CfgXml.textOf(info, "StartEventID", ""), cfg.startSkillModelList);
            SkillEventParser.parse(CfgXml.textOf(info, "EndEventID", ""), cfg.endSkillModelList);
            SkillEventParser.parse(CfgXml.textOf(info, "EventID", ""), cfg.skillModelList);
            passiveSkillCfgMap.put(id, cfg);
        }
        requireNotEmpty(passiveSkillCfgMap, "SkillCfg_passitive.xml");
    }

    private void loadBloodSeekCfg() {
        loadPassiveEffectCfg("SkillCfg_bloodseek", bloodSeekCfgMap, false);
        requireNotEmpty(bloodSeekCfgMap, "SkillCfg_bloodseek.xml");
    }

    private void loadReboundCfg() {
        loadPassiveEffectCfg("SkillCfg_rebound", reboundCfgMap, false);
        requireNotEmpty(reboundCfgMap, "SkillCfg_rebound.xml");
    }

    private void loadReliveCfg() {
        loadPassiveEffectCfg("SkillCfg_relive", reliveCfgMap, true);
        requireNotEmpty(reliveCfgMap, "SkillCfg_relive.xml");
    }

    private void loadPassiveEffectCfg(String rootName, Map<Integer, SPassiveEffectCfg> target, boolean relive) {
        for (Element info : infosOf(rootName)) {
            int id = CfgXml.attrIntOf(info, "un32ID", 0);
            if (id == 0) {
                continue;
            }
            SPassiveEffectCfg cfg = new SPassiveEffectCfg();
            cfg.passitiveEffectID = id;
            if (relive) {
                cfg.waitMilSec = CfgXml.intOf(info, "n32WaitMilSec", 0);
                cfg.baseHP = CfgXml.intOf(info, "n32BaseHP", 0);
                cfg.percentHP = CfgXml.intOf(info, "n32PercentHP", 0);
                cfg.baseMP = CfgXml.intOf(info, "n32BaseMP", 0);
                cfg.percentMP = CfgXml.intOf(info, "n32PercentMP", 0);
            } else {
                cfg.baseValue = CfgXml.intOf(info, "n32BaseValue", 0);
                cfg.percent = CfgXml.intOf(info, "n32HarmRate", 0);
                cfg.targetHealthPercent = CfgXml.intOf(info, "n32TargetLifeRate", 0);
                cfg.selfHealthPercent = CfgXml.intOf(info, "n32SelfLifeRate", 0);
            }
            target.put(id, cfg);
        }
    }

    // ------------------------------------------------------------ 公共填充

    private List<Element> infosOf(String rootName) {
        Element root = CfgXml.loadRoot(DIR + rootName + ".xml");
        return CfgXml.children(root, "info");
    }

    private void fillBase(Element info, SSkillModelBaseCfg cfg, int modelType,
        String targetKey, String eventKey) {
        cfg.skillModelID = CfgXml.attrIntOf(info, "un32ID", 0);
        cfg.skillModelType = modelType;
        cfg.isCoolDown = CfgXml.boolOf(info, "bIsCoolDown", false);
        cfg.triggerRate = CfgXml.intOf(info, "n32TriggerRate", 0);
        cfg.ifAffectBuilding = CfgXml.boolOf(info, "bIfAffectBuilding", false);
        cfg.ifAffectHero = CfgXml.boolOf(info, "bIfAffectHero", false);
        cfg.ifAffectMonster = CfgXml.boolOf(info, "bIfAffectMonster", false);
        // C++ 默认值为 1：XML 无该键时保持可移动/可打断
        cfg.isCanMove = CfgXml.boolOf(info, "bIsCanMove", true);
        cfg.isCanBreak = CfgXml.boolOf(info, "bIsCanBreak", true);
        cfg.targetType = CfgXml.intOf(info, targetKey, 0);
        SkillEventParser.parse(CfgXml.textOf(info, eventKey, ""), cfg.skillModelList);
    }

    private void fillEffectInfo(Element info, SEffectInfo effect) {
        effect.effectCate = CfgXml.intOf(info, "n32EffectID", 0);
        effect.effectBaseValue = CfgXml.intOf(info, "eEffectValue", 0);
        effect.effectRate = CfgXml.intOf(info, "eEffectRate", 0);
        effect.ifBlastAttack = CfgXml.boolOf(info, "bEffectIsCritical", false);
        effect.blastAttPercent = CfgXml.intOf(info, "eEffectCriticalPosb", 0);
        effect.blastAttRate = CfgXml.intOf(info, "eEffectCriticalPercent", 0);
        SkillEventParser.parseRateList(CfgXml.textOf(info, "eEffectPlusRate", ""),
            effect.addCacuCate, effect.addCacuValue);
        SkillEventParser.parseRateList(CfgXml.textOf(info, "eEffectMultiplyRate", ""),
            effect.multCacuCate, effect.multCacuValue);
    }

    /**
     * 与 C++ 一致：空表不算加载失败（原件只打日志），这里记录 warn 便于排查。
     * 资源缺失或字段非法由 CfgXml 抛异常，不受此方法影响。
     */
    private static void requireNotEmpty(Map<?, ?> map, String fileName) {
        if (map.isEmpty()) {
            LOGGER.warn("[CsSkillCfgManager] config table is empty: {}", fileName);
        }
    }
}
