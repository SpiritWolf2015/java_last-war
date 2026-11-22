package com.gzc.just.play.last.war.centralserver.config.cs;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.w3c.dom.Element;

import com.gzc.just.play.last.war.common.config.cs.CfgXml;
import com.gzc.just.play.last.war.common.config.cs.GoodCPInfo;
import com.gzc.just.play.last.war.common.config.cs.SFightProperty;
import com.gzc.just.play.last.war.common.config.cs.SGoodsCfg;
import com.gzc.just.play.last.war.common.config.cs.SHeroCfg;
import com.gzc.just.play.last.war.common.config.cs.SNPCCfg;
import com.gzc.just.play.last.war.common.config.cs.SRobotAICfg;
import com.gzc.just.play.last.war.common.config.cs.SRobotAIPathCfg;
import com.gzc.just.play.last.war.common.config.cs.SShopCfg;
import com.gzc.just.play.last.war.common.config.cs.UpInfo;

/**
 * CentralServer 侧配置管理器（移植 C++ CCSCfgMgr 中「需要下发给 SceneServer」的那部分）。
 *
 * 当前实现四张主表：HeroCfg、NPCCfg、GoodsCfg（ItemCfg + CombineCfg）、ShopCfg。
 * 加载范式与 MapLogicCfgManager 一致：classpath 资源 + DOM 解析；
 * 资源缺失或字段非法一律抛异常，启动即失败，不做静默兜底。
 */
@Component("csCfgManager")
public class CsCfgManager {

    private static final Logger LOGGER = LoggerFactory.getLogger(CsCfgManager.class);

    private static final String HERO_CFG_PATH = "CSBattleMgr/HeroCfg.xml";

    private static final String NPC_CFG_PATH = "CSBattleMgr/NPCCfg.xml";

    private static final String ITEM_CFG_PATH = "CSBattleMgr/ItemCfg.xml";

    private static final String COMBINE_CFG_PATH = "CSBattleMgr/CombineCfg.xml";

    private static final String SHOP_CFG_PATH = "CSBattleMgr/ShopCfg.xml";

    private static final String ROBOT_AI_CFG_PATH = "CSBattleMgr/RobotAICfg.xml";

    private static final String ROBOT_PATH_CFG_PATH = "CSBattleMgr/RobotPath.xml";

    /** 每行配置的千倍换算（C++ 里 CP/恢复类字段按千分之一存储） */
    private static final int SCALE_1000 = 1000;

    /** 商店页数（C++ n32PageNum 1..5） */
    private static final int SHOP_PAGE_NUM = 5;

    private final Map<Integer, SHeroCfg> heroCfgMap = new LinkedHashMap<>();

    private final Map<Integer, SNPCCfg> npcCfgMap = new LinkedHashMap<>();

    private final Map<Integer, SGoodsCfg> goodsCfgMap = new LinkedHashMap<>();

    private final Map<Integer, SShopCfg> shopCfgMap = new LinkedHashMap<>();

    /** C++ 对同一份 RobotAICfg.xml 按三种 AI 类型各加载一次，故这里是 3 份叠加 */
    private final List<SRobotAICfg> robotAICfgs = new ArrayList<>();

    private final Map<Integer, SRobotAIPathCfg> robotAIPathCfgMap = new LinkedHashMap<>();

    @PostConstruct
    public void init() {
        loadHeroCfg();
        loadNpcCfg();
        loadGoodsCfg();
        loadShopCfg();
        loadRobotAICfg();
        loadRobotAIPathCfg();
        LOGGER.info("[CsCfgManager] loaded hero={} npc={} goods={} shop={} robotAI={} robotPath={}",
            heroCfgMap.size(), npcCfgMap.size(), goodsCfgMap.size(), shopCfgMap.size(),
            robotAICfgs.size(), robotAIPathCfgMap.size());
    }

    public List<SRobotAICfg> getRobotAICfgs() {
        return robotAICfgs;
    }

    public Map<Integer, SRobotAIPathCfg> getRobotAIPathCfgMap() {
        return robotAIPathCfgMap;
    }

    public Map<Integer, SHeroCfg> getHeroCfgMap() {
        return heroCfgMap;
    }

    public Map<Integer, SNPCCfg> getNpcCfgMap() {
        return npcCfgMap;
    }

    public Map<Integer, SGoodsCfg> getGoodsCfgMap() {
        return goodsCfgMap;
    }

    public Map<Integer, SShopCfg> getShopCfgMap() {
        return shopCfgMap;
    }

    // ------------------------------------------------------------------ HeroCfg

    private void loadHeroCfg() {
        Element root = CfgXml.loadRoot(HERO_CFG_PATH);
        for (Element info : CfgXml.children(root, "info")) {
            int eot = CfgXml.intOf(info, "szNOStr", 0);
            if (eot == 0) {
                continue;
            }
            SHeroCfg cfg = new SHeroCfg();
            cfg.eOT = eot;
            cfg.magicCate = CfgXml.intOf(info, "eMagicCate", 0);
            cfg.attackWay = CfgXml.intOf(info, "eAttackWay", 0);
            cfg.baseExp = CfgXml.intOf(info, "n32BaseExp", 0);
            cfg.expGrowth = CfgXml.intOf(info, "n32ExpGrowth", 0);
            cfg.cpRecover = CfgXml.intOf(info, "n32CPRecover", 0) * SCALE_1000;
            cfg.collideRadius = CfgXml.intOf(info, "n32CollideRadious", 0);

            fillHeroFightProperty(info, cfg);

            for (int i = 1; i <= cfg.skillList.length; i++) {
                cfg.skillList[i - 1] = CfgXml.intOf(info, "un32SkillType" + i, 0);
            }
            // XML 只有 un32SkillTypeP 一个键，[1][2] 无配置来源（与 C++ 一致）
            cfg.passitiveSkillList[0] = CfgXml.intOf(info, "un32SkillTypeP", 0);

            System.arraycopy(CfgXml.posOf(info, "EmitPos"), 0, cfg.emitPos, 0, 3);
            System.arraycopy(CfgXml.posOf(info, "HitPos"), 0, cfg.onHitPos, 0, 3);

            // un32PreItem + un32MidItem + un32ProItem 三段顺序拼接（C++ 无越界检查，这里截断到 32）
            int index = 0;
            for (String key : new String[]{"un32PreItem", "un32MidItem", "un32ProItem"}) {
                for (int item : CfgXml.intListOf(info, key, cfg.buyItemList.length)) {
                    if (index >= cfg.buyItemList.length) {
                        break;
                    }
                    cfg.buyItemList[index++] = item;
                }
            }
            heroCfgMap.put(eot, cfg);
        }
        if (heroCfgMap.isEmpty()) {
            throw new IllegalStateException("HeroCfg loaded but empty: " + HERO_CFG_PATH);
        }
    }

    private void fillHeroFightProperty(Element info, SHeroCfg cfg) {
        SFightProperty base = cfg.baseFP;
        SFightProperty growth = cfg.growthFP;
        base.phyAttPower = CfgXml.intOf(info, "n32BasePhyAttPower", 0);
        base.magicAttPower = CfgXml.intOf(info, "n32BaseMagAttPower", 0);
        base.phyDefAbility = CfgXml.intOf(info, "n32BasePhyDef", 0);
        base.magicDefAbility = CfgXml.intOf(info, "n32BaseMagDef", 0);
        base.moveSpeed = CfgXml.intOf(info, "n32BaseMoveSpeed", 0);
        base.attackSpeed = CfgXml.intOf(info, "n32BaseAttackSpeed", 0);
        base.attackDist = CfgXml.intOf(info, "n32AttackDist", 0);
        base.maxHP = CfgXml.intOf(info, "n32BaseMaxHP", 0);
        base.maxMP = CfgXml.intOf(info, "n32BaseMaxMP", 0);
        base.hpRecover = CfgXml.intOf(info, "n32BaseHPRecover", 0);
        base.mpRecover = CfgXml.intOf(info, "n32BaseMPRecover", 0);
        base.reliveSecond = CfgXml.intOf(info, "n32BaseReliveTime", 0);

        growth.phyAttPower = CfgXml.intOf(info, "n32PhyAttGrowth", 0);
        growth.magicAttPower = CfgXml.intOf(info, "n32MagAttGrowth", 0);
        growth.phyDefAbility = CfgXml.intOf(info, "n32PhyDefGrowth", 0);
        growth.magicDefAbility = CfgXml.intOf(info, "n32MagDefGrowth", 0);
        growth.moveSpeed = CfgXml.intOf(info, "n32MoveSpeedGrowth", 0);
        growth.attackSpeed = CfgXml.intOf(info, "n32AttackSpeedGrowth", 0);
        growth.maxHP = CfgXml.intOf(info, "n32MaxHPGrowth", 0);
        growth.maxMP = CfgXml.intOf(info, "n32MaxMPGrowth", 0);
        growth.hpRecover = CfgXml.intOf(info, "n32HPRecoverGrowth", 0);
        growth.mpRecover = CfgXml.intOf(info, "n32MPRecoverGrowth", 0);
        growth.reliveSecond = CfgXml.intOf(info, "n32ReliveGrowth", 0);
    }

    // ------------------------------------------------------------------- NPCCfg

    private void loadNpcCfg() {
        Element root = CfgXml.loadRoot(NPC_CFG_PATH);
        for (Element info : CfgXml.children(root, "info")) {
            int eot = CfgXml.attrIntOf(info, "un32ID", 0);
            if (eot == 0) {
                continue;
            }
            SNPCCfg cfg = new SNPCCfg();
            cfg.eOT = eot;
            cfg.race = CfgXml.intOf(info, "eRace", 0);
            cfg.attendantCate = CfgXml.intOf(info, "eAttendantCate", 0);
            cfg.magicCate = CfgXml.intOf(info, "eMagicCate", 0);
            cfg.npcCate = CfgXml.intOf(info, "eNpcType", 1);
            cfg.npcCateChild = CfgXml.intOf(info, "eNpcChildType", 1);
            cfg.aiCate = CfgXml.intOf(info, "eAICate", 0);
            cfg.aiTarID = CfgXml.intOf(info, "un32AITarID", 0);
            cfg.pursueDist = CfgXml.intOf(info, "n32PursueDist", 0);
            cfg.guardDist = CfgXml.intOf(info, "n32GuardDist", 0);
            cfg.attMode = CfgXml.intOf(info, "eAttackMode", 0);
            cfg.attackWay = CfgXml.intOf(info, "eAttackWay", 0);

            SFightProperty fp = cfg.baseFP;
            fp.attackDist = CfgXml.intOf(info, "n32AttackDist", 0);
            fp.phyAttPower = CfgXml.intOf(info, "n32AttackPower", 0);
            fp.magicAttPower = CfgXml.intOf(info, "n32MagAttackPower", 0);
            fp.phyDefAbility = CfgXml.intOf(info, "n32DefenseAbility", 0);
            fp.magicDefAbility = CfgXml.intOf(info, "n32MagDefenseAbility", 0);
            fp.moveSpeed = CfgXml.intOf(info, "n32MoveSpeed", 0);
            fp.attackSpeed = CfgXml.intOf(info, "n32AttackSpeed", 0);
            fp.maxHP = CfgXml.intOf(info, "n32MaxHP", 0);
            fp.maxMP = CfgXml.intOf(info, "n32MaxMP", 0);
            fp.hpRecover = CfgXml.intOf(info, "n32HPRecover", 0) * SCALE_1000;
            fp.mpRecover = CfgXml.intOf(info, "n32MPRecover", 0) * SCALE_1000;

            cfg.gotExp = CfgXml.intOf(info, "n32GotExp", 0);
            cfg.killGotCP = CfgXml.intOf(info, "n32KillCP", 0) * SCALE_1000;
            cfg.consumeCP = CfgXml.intOf(info, "n32ConsumeCP", 0) * SCALE_1000;
            cfg.ifCanControl = CfgXml.boolOf(info, "bIfCanControl", false);
            cfg.collideRadius = CfgXml.intOf(info, "n32CollideRadius", 0);

            for (int i = 1; i <= cfg.skillList.length; i++) {
                cfg.skillList[i - 1] = CfgXml.intOf(info, "un32SkillType" + i, 0);
            }
            int[] passives = CfgXml.intListOf(info, "un32PassSkillID", cfg.passiveSkillID.length);
            System.arraycopy(passives, 0, cfg.passiveSkillID, 0, cfg.passiveSkillID.length);

            cfg.campID = CfgXml.intOf(info, "eCamp", 0);
            cfg.shopID = CfgXml.intOf(info, "un32ShopID", 0);
            cfg.wmGroupCate = CfgXml.intOf(info, "n32GroupID", 0);
            cfg.isLocked = CfgXml.intOf(info, "n32IsLocked", 0) > 0;

            System.arraycopy(CfgXml.posOf(info, "EmitPos"), 0, cfg.emitPos, 0, 3);
            System.arraycopy(CfgXml.posOf(info, "HitPos"), 0, cfg.onHitPos, 0, 3);

            // 吸收属性三列表：仅野怪（1）与士兵（2）解析，下标为属性枚举 id
            if (cfg.npcCate == NPC_CATE_WIDE_ANIMAL || cfg.npcCate == NPC_CATE_SOLIDER) {
                fillAbsorbAttributes(info, cfg);
            }
            npcCfgMap.put(eot, cfg);
        }
        if (npcCfgMap.isEmpty()) {
            throw new IllegalStateException("NPCCfg loaded but empty: " + NPC_CFG_PATH);
        }
    }

    private static final int NPC_CATE_WIDE_ANIMAL = 1;

    private static final int NPC_CATE_SOLIDER = 2;

    private void fillAbsorbAttributes(Element info, SNPCCfg cfg) {
        int[] attList = CfgXml.intListOf(info, "eConsumeAtt", cfg.consumePer.length);
        int[] valueList = CfgXml.intListOf(info, "n32ConsumeValue", cfg.absorbAttriChange.length);
        int[] perList = CfgXml.intListOf(info, "n32ConsumePer", cfg.consumePer.length);
        int min = Math.min(attList.length, Math.min(valueList.length, perList.length));
        for (int i = 0; i < min; i++) {
            int att = attList[i];
            if (att <= 0 || att >= cfg.consumePer.length) {
                continue;
            }
            cfg.absorbAttriChange[att] = valueList[i];
            cfg.consumePer[att] = perList[i];
        }
    }

    // ----------------------------------------------------------------- GoodsCfg

    private void loadGoodsCfg() {
        loadItemCfg();
        loadCombineCfg();
        if (goodsCfgMap.isEmpty()) {
            throw new IllegalStateException("GoodsCfg loaded but empty: " + ITEM_CFG_PATH);
        }
    }

    private void loadItemCfg() {
        Element root = CfgXml.loadRoot(ITEM_CFG_PATH);
        for (Element info : CfgXml.children(root, "info")) {
            int goodsId = CfgXml.attrIntOf(info, "un32GoodsID", 0);
            if (goodsId == 0) {
                continue;
            }
            SGoodsCfg cfg = new SGoodsCfg();
            cfg.goodsID = goodsId;
            cfg.eOT = goodsId;
            cfg.typeID = CfgXml.intOf(info, "un8TypeID", 0);

            int[] attrKeys = CfgXml.intListOf(info, "attributeKeyList", cfg.effectList.length);
            int[] attrVals = CfgXml.intListOf(info, "attributeValList", cfg.effectList.length);
            int[] attrPers = CfgXml.intListOf(info, "attributePerList", cfg.effectList.length);
            for (int i = 0; i < cfg.effectList.length; i++) {
                cfg.effectList[i].attr = attrKeys[i];
                cfg.effectList[i].val = attrVals[i];
                cfg.effectList[i].percent = attrPers[i];
            }

            cfg.useTimes = CfgXml.intOf(info, "un8UseTimes", 0);
            cfg.usedDestory = CfgXml.boolOf(info, "bDestroyAfterUsed", false);
            cfg.skillID = CfgXml.intOf(info, "un32SkillID", 0);
            int[] passives = CfgXml.intListOf(info, "un32PassSkillID", cfg.passiveSkillID.length);
            System.arraycopy(passives, 0, cfg.passiveSkillID, 0, cfg.passiveSkillID.length);
            cfg.usedAfterBuyed = CfgXml.boolOf(info, "bUsedAfterBuyed", false);
            cfg.cdTime = CfgXml.intOf(info, "un32CdTime", 0) * SCALE_1000;
            cfg.uniqueID = CfgXml.boolOf(info, "bUniqueID", false);
            cfg.overlapTimes = CfgXml.intOf(info, "un8OverlapTimes", 0);
            cfg.cpCostType = CfgXml.intOf(info, "un8CPCostType", 0);
            cfg.cpCost = CfgXml.intOf(info, "n32CPCost", 0) * SCALE_1000;
            cfg.functionType = CfgXml.intOf(info, "un8FunctionType", 0);
            cfg.uniqueTypeID = CfgXml.intOf(info, "un32UniqueTypeID", 0);
            cfg.combineCPCost = CfgXml.intOf(info, "n32CombineCPCost", 0);
            cfg.ifCanBuyWhenDeath = CfgXml.boolOf(info, "bIsCanDeathToBuy", false);

            goodsCfgMap.put(goodsId, cfg);
        }
    }

    /** CombineCfg 提供合成关系：父件与两个子件互相关联 */
    private void loadCombineCfg() {
        Element root = CfgXml.loadRoot(COMBINE_CFG_PATH);
        for (Element info : CfgXml.children(root, "info")) {
            int parentId = CfgXml.attrIntOf(info, "un32ItemID", 0);
            if (parentId == 0) {
                continue;
            }
            int child1 = CfgXml.intOf(info, "un32ChildID1", 0);
            int child2 = CfgXml.intOf(info, "un32ChildID2", 0);
            SGoodsCfg parent = goodsCfgMap.get(parentId);
            if (parent != null) {
                parent.compose.child1Type = child1;
                parent.compose.child2Type = child2;
            }
            linkUpInfo(child1, parentId, child2);
            if (child1 != child2) {
                linkUpInfo(child2, parentId, child1);
            }
        }
    }

    private void linkUpInfo(int childId, int parentId, int brotherId) {
        SGoodsCfg child = goodsCfgMap.get(childId);
        if (child == null) {
            return;
        }
        for (UpInfo up : child.compose.upInfo) {
            if (up.parentType == 0) {
                up.parentType = parentId;
                up.brotherType = brotherId;
                return;
            }
        }
    }

    // ------------------------------------------------------------------ ShopCfg

    private void loadShopCfg() {
        Element root = CfgXml.loadRoot(SHOP_CFG_PATH);
        for (Element info : CfgXml.children(root, "info")) {
            int shopId = CfgXml.attrIntOf(info, "n32ShopID", 0);
            if (shopId == 0) {
                continue;
            }
            SShopCfg cfg = new SShopCfg();
            cfg.eOT = shopId;
            for (int page = 1; page <= SHOP_PAGE_NUM; page++) {
                String itemKey = "un32ItemIDPage" + page;
                String typeKey = "un8CostTypePage" + page;
                String costKey = "n32CPCostPage" + page;
                String itemText = CfgXml.textOf(info, itemKey, null);
                String typeText = CfgXml.textOf(info, typeKey, null);
                String costText = CfgXml.textOf(info, costKey, null);
                if (itemText == null || typeText == null || costText == null) {
                    break;
                }
                if (CfgXml.listSize(itemText) != CfgXml.listSize(typeText)
                    || CfgXml.listSize(itemText) != CfgXml.listSize(costText)) {
                    break;
                }
                int[] items = CfgXml.parseIntList(itemText, Integer.MAX_VALUE / 4);
                int[] types = CfgXml.parseIntList(typeText, Integer.MAX_VALUE / 4);
                int[] costs = CfgXml.parseIntList(costText, Integer.MAX_VALUE / 4);
                // C++ 缺陷复刻：每页只占用一个 sGoodCPInfo 下标，且同一页内后一个元素覆盖前一个，
                // 因此实际生效的是该页列表的最后一个元素。
                int last = Math.min(items.length, Math.min(types.length, costs.length)) - 1;
                if (last < 0) {
                    continue;
                }
                GoodCPInfo slot = cfg.goodCPInfo[page - 1];
                slot.goodsID = items[last];
                slot.cpType = types[last];
                slot.cpCost = costs[last];
            }
            shopCfgMap.put(shopId, cfg);
        }
        if (shopCfgMap.isEmpty()) {
            throw new IllegalStateException("ShopCfg loaded but empty: " + SHOP_CFG_PATH);
        }
    }

    /** 供测试与自检使用：返回各表条目数 */
    public Map<String, Integer> snapshotSize() {
        Map<String, Integer> sizes = new LinkedHashMap<>();
        sizes.put("hero", heroCfgMap.size());
        sizes.put("npc", npcCfgMap.size());
        sizes.put("goods", goodsCfgMap.size());
        sizes.put("shop", shopCfgMap.size());
        sizes.put("robotAI", robotAICfgs.size());
        sizes.put("robotPath", robotAIPathCfgMap.size());
        return sizes;
    }

    // --------------------------------------------------------------- RobotAI 配置

    /** ERobotAIType：0=Guide，1=PvE，2=Match；C++ 对同一 XML 按三种类型各加载一次 */
    private void loadRobotAICfg() {
        for (int aiType = 0; aiType <= 2; aiType++) {
            loadRobotAICfgByType(aiType);
        }
        if (robotAICfgs.isEmpty()) {
            throw new IllegalStateException("RobotAICfg loaded but empty: " + ROBOT_AI_CFG_PATH);
        }
    }

    private void loadRobotAICfgByType(int aiType) {
        Element root = CfgXml.loadRoot(ROBOT_AI_CFG_PATH);
        for (Element info : CfgXml.children(root, "info")) {
            int id = CfgXml.attrIntOf(info, "un32ID", 0);
            if (id == 0) {
                continue;
            }
            SRobotAICfg cfg = new SRobotAICfg();
            cfg.aiType = aiType;
            cfg.id = id;
            cfg.modelID = CfgXml.intOf(info, "n32FunctionID", 0);
            cfg.nodeType = CfgXml.intOf(info, "n32NodeID", 0);
            cfg.parentID = CfgXml.intOf(info, "n32ExNodeID", 0);
            int[] params = CfgXml.intListOf(info, "n32Value", cfg.parameters.length);
            System.arraycopy(params, 0, cfg.parameters, 0, cfg.parameters.length);
            robotAICfgs.add(cfg);
        }
    }

    private void loadRobotAIPathCfg() {
        Element root = CfgXml.loadRoot(ROBOT_PATH_CFG_PATH);
        for (Element info : CfgXml.children(root, "info")) {
            int id = CfgXml.attrIntOf(info, "un32ID", 0);
            if (id == 0) {
                continue;
            }
            SRobotAIPathCfg cfg = new SRobotAIPathCfg();
            cfg.id = id;
            cfg.mapID = CfgXml.intOf(info, "n32MapID", 0);
            cfg.campID = CfgXml.intOf(info, "n32CampID", 0);
            cfg.pathID = CfgXml.intOf(info, "n32NodeID", 0);
            cfg.x = CfgXml.floatOf(info, "n32NodeX", 0f);
            cfg.y = CfgXml.floatOf(info, "n32NodeY", 0f);
            cfg.z = CfgXml.floatOf(info, "n32NodeZ", 0f);
            robotAIPathCfgMap.put(id, cfg);
        }
        if (robotAIPathCfgMap.isEmpty()) {
            throw new IllegalStateException("RobotAIPathCfg loaded but empty: " + ROBOT_PATH_CFG_PATH);
        }
    }

    /** 供后续扇出使用：全部英雄配置（按 eOT 升序不变，保持加载顺序） */
    public List<SHeroCfg> allHeroCfgs() {
        return List.copyOf(heroCfgMap.values());
    }
}
