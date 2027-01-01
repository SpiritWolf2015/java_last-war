package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.HashSet;
import java.util.Set;
import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.goods.GoodsDecreaseReason;
import com.gzc.just.play.last.war.sceneserver.battle.goods.GoodsMutationResult;
import com.gzc.just.play.last.war.sceneserver.battle.goods.GoodsUseResult;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCombatAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitBehaviorAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.GoodsSlotTable;
import com.gzc.just.play.last.war.sceneserver.config.GoodsBuyConfig;
import com.gzc.just.play.last.war.sceneserver.config.GoodsBuyPlan;
import com.gzc.just.play.last.war.sceneserver.config.GoodsCostType;
import com.gzc.just.play.last.war.sceneserver.config.GoodsEffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.HeroConsts;
import com.gzc.just.play.last.war.sceneserver.process.HeroGoodsSlotAccess;

/**
 * battle 内 goods 规则编排服务：统一承接 buy/sell/move 的规则执行与结果判定。
 *
 * <p>入口只收单位主键与道具参数；状态读写经 {@link GoodsSlotTable} 以主键定位的
 * 具名入口，SHALL NOT 直接持有或写入实体。
 */
@BattleScope
public class BattleGoodsRuleService implements InBattleService {

    /** 英雄道具槽写入规则窄接口，由编译期图注入。 */
    private final HeroGoodsSlotAccess heroGoodsSlotAccess;

    private final BattleConfigLookup configLookup;

    private final BattleEffectChainAccess effectChain;

    private final BattleUnitSpaceLookup unitSpace;

    private final GoodsSlotTable goodsSlots;

    /** 英雄贫血化业务能力，由编译期图注入。 */
    private final HeroServiceAccess heroServiceAccess;

    /** 本场单位查询服务，由编译期图注入。 */
    private final GameUnitQueryService gameUnitQueryService;

    @Inject
    public BattleGoodsRuleService(BattleConfigLookup configLookup,
        BattleEffectChainAccess effectChain, BattleUnitSpaceLookup unitSpace, GoodsSlotTable goodsSlots,
        GameUnitQueryService gameUnitQueryService, HeroGoodsSlotAccess heroGoodsSlotAccess,
        HeroServiceAccess heroServiceAccess) {
        this.heroServiceAccess = heroServiceAccess;
        this.heroGoodsSlotAccess = heroGoodsSlotAccess;
        this.configLookup = configLookup;
        this.effectChain = effectChain;
        this.unitSpace = unitSpace;
        this.goodsSlots = goodsSlots;
        this.gameUnitQueryService = gameUnitQueryService;
    }

    /** 按主键解析本场行为能力域，供 dao 具名入口使用。 */
    private BattleUnitBehaviorAccess behaviorAccess(long heroId) {
        return gameUnitQueryService.getBehaviorAccess(unitSpace.getUnit(heroId));
    }

    /** 按主键解析本场战斗能力域，供 dao 具名入口使用。 */
    private BattleCombatAccess combatAccess(long heroId) {
        return gameUnitQueryService.getCombatAccess(unitSpace.getUnit(heroId));
    }

    public GoodsMutationResult buyGoods(long heroId, int itemTypeId) {
        if (!goodsSlots.contains(heroId) || itemTypeId <= 0) {
            return GoodsMutationResult.noop();
        }

        GoodsBuyPlan buyPlan = goodsSlots.buildBuyPlan(heroId, itemTypeId, configLookup.getUnitConfig());
        if (buyPlan == null || buyPlan.originalGoods == null || buyPlan.finalGoods == null) {
            return GoodsMutationResult.noop();
        }
        if (goodsSlots.isDead(heroId) && !buyPlan.originalGoods.canBuyWhenDead) {
            return GoodsMutationResult.noop();
        }

        Set<Integer> consumeSlots = buyPlan.consumeSlots == null
            ? new HashSet<>()
            : new HashSet<>(buyPlan.consumeSlots);
        if (hasGoodsUniqueConflict(heroId, buyPlan.finalGoods, consumeSlots)) {
            return GoodsMutationResult.noop();
        }

        int insertSlot = resolveBuyGoodsInsertSlot(heroId, buyPlan.finalGoods, consumeSlots);
        if (insertSlot < 0) {
            return GoodsMutationResult.noop();
        }

        int cost = Math.max(0, buyPlan.consumeCp);
        GoodsCostType costType = GoodsCostType.fromCode(buyPlan.cpCostType);
        if (!consumeBuyGoodsCp(heroId, costType, cost)) {
            return GoodsMutationResult.noop();
        }

        if (buyPlan.consumeSlots != null) {
            for (Integer slot : buyPlan.consumeSlots) {
                if (slot != null) {
                    decreaseGoodsInSlot(heroId, slot, GoodsDecreaseReason.COMPOSE);
                }
            }
        }

        insertBoughtGoods(heroId, insertSlot, buyPlan.finalGoods, buyPlan.composed);

        if (buyPlan.finalGoods.usedAfterBuyed) {
            boolean used = tryAutoUseBoughtGoods(heroId, buyPlan.finalGoods);
            if (used && buyPlan.finalGoods.usedDestroy) {
                decreaseGoodsInSlot(heroId, insertSlot, GoodsDecreaseReason.USE);
            }
        }

        return GoodsMutationResult.changed(cost > 0, true, true);
    }

    public GoodsMutationResult sellGoods(long heroId, int goodsPos) {
        if (!goodsSlots.contains(heroId) || goodsPos < 0 || goodsPos >= goodsSlots.getGoodsSlotSize(heroId,
            heroServiceAccess)) {
            return GoodsMutationResult.noop();
        }

        int goodsTypeId = goodsSlots.getGoodsTypeIdAt(heroId, goodsPos, heroServiceAccess);
        int goodsCount = goodsSlots.getGoodsCountAt(heroId, goodsPos, heroServiceAccess);
        if (goodsTypeId <= 0 || goodsCount <= 0) {
            return GoodsMutationResult.noop();
        }

        GoodsBuyConfig goodsCfg = configLookup.getUnitConfig().getGoodsBuyConfig(goodsTypeId);
        if (goodsCfg == null) {
            return GoodsMutationResult.noop();
        }
        if (goodsSlots.isDead(heroId) && !goodsCfg.canBuyWhenDead) {
            return GoodsMutationResult.noop();
        }

        int refundCp = Math.max(0, goodsCfg.cpCost) / 2;
        GoodsCostType costType = GoodsCostType.fromCode(goodsCfg.cpCostType);
        if (refundCp > 0 && !grantGoodsCp(heroId, costType, refundCp)) {
            return GoodsMutationResult.noop();
        }

        decreaseGoodsInSlot(heroId, goodsPos, GoodsDecreaseReason.SELL);
        return GoodsMutationResult.changed(refundCp > 0, true, true);
    }

    public GoodsMutationResult moveGoods(long heroId, int fromPos, int toPos) {
        if (heroId <= 0
            || fromPos < 0
            || toPos < 0
            || fromPos >= goodsSlots.getGoodsSlotSize(heroId, heroServiceAccess)
            || toPos >= goodsSlots.getGoodsSlotSize(heroId, heroServiceAccess)
            || fromPos == toPos) {
            return GoodsMutationResult.noop();
        }
        if (!goodsSlots.hasGoodsAt(heroId, fromPos, heroServiceAccess)) {
            return GoodsMutationResult.noop();
        }

        goodsSlots.swapGoodsSlots(heroId, fromPos, toPos, behaviorAccess(heroId));
        return GoodsMutationResult.changed(false, true, false);
    }

    public GoodsUseResult useGoods(long heroId, int goodsPos) {
        if (!goodsSlots.contains(heroId) || goodsSlots.isDead(heroId) || goodsPos < 0
            || goodsPos >= goodsSlots.getGoodsSlotSize(heroId, heroServiceAccess)) {
            return GoodsUseResult.noop();
        }

        int skillId = goodsSlots.getGoodsSkillIdAt(heroId, goodsPos, heroServiceAccess);
        if (skillId <= 0 || !goodsSlots.hasGoodsAt(heroId, goodsPos, heroServiceAccess)
            || goodsSlots.isGoodsInvalidButNotDestroyAt(heroId, goodsPos, heroServiceAccess)) {
            return GoodsUseResult.noop();
        }

        decreaseGoodsInSlot(heroId, goodsPos, GoodsDecreaseReason.USE);
        return GoodsUseResult.changed(skillId, true, true);
    }

    private boolean consumeBuyGoodsCp(long heroId, GoodsCostType costType, int cost) {
        if (!goodsSlots.contains(heroId) || cost < 0) {
            return false;
        }
        if (cost == 0) {
            return costType != GoodsCostType.INVALID;
        }

        if (costType == GoodsCostType.PERSONAL) {
            return goodsSlots.getPersonalCp(heroId) >= cost
                && goodsSlots.changePersonalCp(heroId, -cost, combatAccess(heroId));
        } else if (costType == GoodsCostType.TEAM) {
            return goodsSlots.getTeamCp(heroId) >= cost && goodsSlots.changeTeamCp(heroId, -cost, combatAccess(heroId));
        }
        return false;
    }

    private boolean grantGoodsCp(long heroId, GoodsCostType costType, int amount) {
        if (!goodsSlots.contains(heroId) || amount < 0) {
            return false;
        }
        if (amount == 0) {
            return true;
        }

        if (costType == GoodsCostType.PERSONAL) {
            return goodsSlots.changePersonalCp(heroId, amount, combatAccess(heroId));
        } else if (costType == GoodsCostType.TEAM) {
            return goodsSlots.changeTeamCp(heroId, amount, combatAccess(heroId));
        }
        return false;
    }

    private boolean hasGoodsUniqueConflict(long heroId,
        GoodsBuyConfig finalGoods,
        Set<Integer> consumeSlots) {
        if (!goodsSlots.contains(heroId) || finalGoods == null) {
            return true;
        }

        for (int i = 0; i < goodsSlots.getGoodsSlotSize(heroId, heroServiceAccess); i++) {
            int projectedCount = getProjectedGoodsCount(heroId, i, consumeSlots);
            if (projectedCount <= 0) {
                continue;
            }

            int projectedTypeId = goodsSlots.getGoodsTypeIdAt(heroId, i, heroServiceAccess);
            if (finalGoods.uniqueId && projectedTypeId == finalGoods.goodsTypeId) {
                return true;
            }
            if (finalGoods.uniqueTypeId <= 0) {
                continue;
            }

            GoodsBuyConfig ownedCfg = configLookup.getUnitConfig().getGoodsBuyConfig(projectedTypeId);
            if (ownedCfg != null && ownedCfg.uniqueTypeId == finalGoods.uniqueTypeId) {
                return true;
            }
        }
        return false;
    }

    private int resolveBuyGoodsInsertSlot(long heroId,
        GoodsBuyConfig finalGoods,
        Set<Integer> consumeSlots) {
        if (!goodsSlots.contains(heroId) || finalGoods == null) {
            return -1;
        }

        int finalSpecialFlag = resolveGoodsSpecialFlag(finalGoods);
        int maxOverlap = Math.max(1, finalGoods.overlapTimes);
        for (int i = 0; i < goodsSlots.getGoodsSlotSize(heroId, heroServiceAccess); i++) {
            int projectedCount = getProjectedGoodsCount(heroId, i, consumeSlots);
            if (projectedCount <= 0) {
                continue;
            }
            if (goodsSlots.getGoodsTypeIdAt(heroId, i, heroServiceAccess) == finalGoods.goodsTypeId
                && goodsSlots.getGoodsSpecialFlagAt(heroId, i, heroServiceAccess)
                    == HeroConsts.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL
                && finalSpecialFlag == HeroConsts.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL
                && projectedCount < maxOverlap) {
                return i;
            }
        }

        for (int i = 0; i < goodsSlots.getGoodsSlotSize(heroId, heroServiceAccess); i++) {
            if (getProjectedGoodsCount(heroId, i, consumeSlots) <= 0) {
                return i;
            }
        }
        return -1;
    }

    private int getProjectedGoodsCount(long heroId, int slot, Set<Integer> consumeSlots) {
        if (!goodsSlots.contains(heroId) || slot < 0 || slot >= goodsSlots.getGoodsSlotSize(heroId,
            heroServiceAccess)) {
            return 0;
        }
        int currentCount = goodsSlots.getGoodsCountAt(heroId, slot, heroServiceAccess);
        if (consumeSlots != null && consumeSlots.contains(slot) && currentCount > 0) {
            return currentCount - 1;
        }
        return currentCount;
    }

    private int resolveGoodsSpecialFlag(GoodsBuyConfig goodsCfg) {
        if (goodsCfg == null) {
            return HeroConsts.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL;
        }
        if (goodsCfg.useTimes == HeroConsts.GOODS_SPECIFICA_FLAG_INFINITE_USE) {
            return HeroConsts.GOODS_SPECIFICA_FLAG_INFINITE_USE;
        }
        if (goodsCfg.useTimes <= 0 && !goodsCfg.usedDestroy) {
            return HeroConsts.GOODS_SPECIFICA_FLAG_INVALID_BUT_NOT_DESTORY;
        }
        return HeroConsts.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL;
    }

    private int resolveBoughtGoodsCount(GoodsBuyConfig goodsCfg) {
        if (goodsCfg == null) {
            return 0;
        }
        if (goodsCfg.useTimes > 0) {
            return goodsCfg.useTimes;
        }
        return 1;
    }

    private int resolveGoodsSkillId(GoodsBuyConfig goodsCfg) {
        if (goodsCfg == null) {
            return 0;
        }
        return Math.max(0, goodsCfg.skillId);
    }

    private void insertBoughtGoods(long heroId, int slot, GoodsBuyConfig goodsCfg, boolean composed) {
        if (!goodsSlots.contains(heroId) || goodsCfg == null || slot < 0
            || slot >= goodsSlots.getGoodsSlotSize(heroId, heroServiceAccess)) {
            return;
        }

        int currentCount = goodsSlots.getGoodsCountAt(heroId, slot, heroServiceAccess);
        int currentTypeId = goodsSlots.getGoodsTypeIdAt(heroId, slot, heroServiceAccess);
        int currentSpecialFlag = goodsSlots.getGoodsSpecialFlagAt(heroId, slot, heroServiceAccess);
        int newSpecialFlag = resolveGoodsSpecialFlag(goodsCfg);
        int newSkillId = resolveGoodsSkillId(goodsCfg);
        int maxOverlap = Math.max(1, goodsCfg.overlapTimes);
        if (currentCount > 0
            && currentTypeId == goodsCfg.goodsTypeId
            && currentSpecialFlag == HeroConsts.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL
            && newSpecialFlag == HeroConsts.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL) {
            goodsSlots.setGoodsSlot(heroId, slot, goodsCfg.goodsTypeId, newSkillId,
                Math.min(maxOverlap, currentCount + 1), composed,
                HeroConsts.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL, heroGoodsSlotAccess);
            goodsSlots.resetGoodsStateAt(heroId, slot, behaviorAccess(heroId));
            applyGoodsRuntimeOnInsert(heroId, goodsCfg);
            return;
        }
        goodsSlots.setGoodsSlot(heroId, slot, goodsCfg.goodsTypeId, newSkillId,
            resolveBoughtGoodsCount(goodsCfg), composed, newSpecialFlag, heroGoodsSlotAccess);
        goodsSlots.resetGoodsStateAt(heroId, slot, behaviorAccess(heroId));
        applyGoodsRuntimeOnInsert(heroId, goodsCfg);
    }

    private void applyGoodsRuntimeOnInsert(long heroId, GoodsBuyConfig goodsCfg) {
        applyGoodsEffects(heroId, goodsCfg, true);
        mountGoodsPassiveSkills(heroId, goodsCfg);
    }

    private void mountGoodsPassiveSkills(long heroId, GoodsBuyConfig goodsCfg) {
        if (!goodsSlots.contains(heroId) || goodsCfg == null) {
            return;
        }
        goodsSlots.mountPassiveSkills(heroId, goodsCfg, effectChain.getPassiveSkillManager(),
            behaviorAccess(heroId), heroServiceAccess);
    }

    private void unmountGoodsPassiveSkills(long heroId, GoodsBuyConfig goodsCfg) {
        if (!goodsSlots.contains(heroId) || goodsCfg == null || goodsCfg.passiveSkillIds == null
            || goodsCfg.passiveSkillIds.isEmpty()) {
            return;
        }
        for (Integer passiveSkillId : goodsCfg.passiveSkillIds) {
            if (passiveSkillId == null || passiveSkillId <= 0
                || hasRemainingGoodsPassive(heroId, passiveSkillId)) {
                continue;
            }
            goodsSlots.unmountPassiveSkill(heroId, passiveSkillId,
                effectChain.getPassiveSkillManager(), behaviorAccess(heroId));
        }
    }

    private boolean hasRemainingGoodsPassive(long heroId, int passiveSkillId) {
        if (!goodsSlots.contains(heroId) || passiveSkillId <= 0) {
            return false;
        }
        for (int i = 0; i < goodsSlots.getGoodsSlotSize(heroId, heroServiceAccess); i++) {
            if (!goodsSlots.hasGoodsAt(heroId, i, heroServiceAccess)) {
                continue;
            }
            GoodsBuyConfig slotCfg =
                configLookup.getUnitConfig().getGoodsBuyConfig(goodsSlots.getGoodsTypeIdAt(heroId, i,
                    heroServiceAccess));
            if (slotCfg != null && slotCfg.passiveSkillIds != null
                && slotCfg.passiveSkillIds.contains(passiveSkillId)) {
                return true;
            }
        }
        return false;
    }

    private void applyGoodsEffects(long heroId, GoodsBuyConfig goodsCfg, boolean add) {
        if (heroId <= 0 || goodsCfg == null || goodsCfg.effects == null || goodsCfg.effects.isEmpty()) {
            return;
        }
        for (GoodsEffectConfig effectCfg : goodsCfg.effects) {
            if (effectCfg == null || effectCfg.attrType <= 0) {
                continue;
            }
            int rawDelta = isRateAttrType(effectCfg.attrType)
                ? resolveGoodsRateDelta(effectCfg) : effectCfg.value;
            goodsSlots.updateGoodsAttribute(heroId, effectCfg.attrType,
                signedGoodsEffectDelta(rawDelta, add), combatAccess(heroId));
        }
    }

    private boolean isRateAttrType(int attrType) {
        return attrType == 20 || attrType == 23 || attrType == 24 || attrType == 31
            || attrType == 33 || attrType == 34 || attrType == 35 || attrType == 36
            || attrType == 37 || attrType == 41;
    }

    private int resolveGoodsRateDelta(GoodsEffectConfig effectCfg) {
        if (effectCfg == null) {
            return 0;
        }
        // 对齐 C++ ChangeFPData：固定值（value/n32ChangeNum）与百分比（percent/n32Percent）可同时生效，
        // Java 这里对 rate 类属性统一累加后再按 add/remove 取符号。
        return effectCfg.value + effectCfg.percent;
    }

    private int signedGoodsEffectDelta(int delta, boolean add) {
        return add ? delta : -delta;
    }

    private void decreaseGoodsInSlot(long heroId, int slot, GoodsDecreaseReason reason) {
        if (!goodsSlots.contains(heroId) || slot < 0 || slot >= goodsSlots.getGoodsSlotSize(heroId, heroServiceAccess)
            || !goodsSlots.hasGoodsAt(heroId, slot, heroServiceAccess)) {
            return;
        }

        int currentCount = goodsSlots.getGoodsCountAt(heroId, slot, heroServiceAccess);
        int currentTypeId = goodsSlots.getGoodsTypeIdAt(heroId, slot, heroServiceAccess);
        int currentSkillId = goodsSlots.getGoodsSkillIdAt(heroId, slot, heroServiceAccess);
        int specialFlag = goodsSlots.getGoodsSpecialFlagAt(heroId, slot, heroServiceAccess);
        GoodsBuyConfig goodsCfg = configLookup.getUnitConfig().getGoodsBuyConfig(currentTypeId);

        if (reason == GoodsDecreaseReason.USE) {
            if (specialFlag == HeroConsts.GOODS_SPECIFICA_FLAG_INVALID_BUT_NOT_DESTORY) {
                return;
            }
            if (specialFlag == HeroConsts.GOODS_SPECIFICA_FLAG_INFINITE_USE) {
                goodsSlots.setGoodsComposedAt(heroId, slot, false, heroServiceAccess);
                goodsSlots.resetGoodsStateAt(heroId, slot, behaviorAccess(heroId));
                return;
            }
        }

        if (specialFlag != HeroConsts.GOODS_SPECIFICA_FLAG_INFINITE_USE) {
            applyGoodsEffects(heroId, goodsCfg, false);
        }

        boolean clearSlot = specialFlag != HeroConsts.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL || currentCount <= 1;
        if (clearSlot) {
            goodsSlots.clearGoodsSlot(heroId, slot, behaviorAccess(heroId));
            unmountGoodsPassiveSkills(heroId, goodsCfg);
            return;
        }

        goodsSlots.setGoodsSlot(heroId, slot, currentTypeId, currentSkillId, currentCount - 1,
            false, HeroConsts.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL, heroGoodsSlotAccess);
        goodsSlots.resetGoodsStateAt(heroId, slot, behaviorAccess(heroId));
    }

    private boolean tryAutoUseBoughtGoods(long heroId, GoodsBuyConfig goodsCfg) {
        if (!goodsSlots.contains(heroId) || goodsCfg == null || goodsCfg.skillId <= 0) {
            return false;
        }

        return goodsSlots.autoUseBoughtGoods(heroId, goodsCfg.skillId, unitSpace);
    }
}
