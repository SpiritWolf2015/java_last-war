package com.gzc.just.play.last.war.sceneserver.battle.goods;

import java.util.HashSet;
import java.util.Set;

import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.config.GoodsBuyConfig;
import com.gzc.just.play.last.war.sceneserver.config.GoodsBuyPlan;
import com.gzc.just.play.last.war.sceneserver.config.GoodsCostType;
import com.gzc.just.play.last.war.sceneserver.config.GoodsEffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitUtils;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.HeroConsts;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.HeroUtils;

/**
 * battle 内 goods 规则服务：统一承接 buy/sell/move 的规则执行、槽位变化与 runtime 副作用。
 */
public class BattleGoodsRuleUtils {

    private final BattleConfigLookup configLookup;

    private final BattleEffectChainAccess effectChain;

    private final BattleUnitSpaceLookup unitSpace;

    public BattleGoodsRuleUtils(BattleConfigLookup configLookup,
        BattleEffectChainAccess effectChain, BattleUnitSpaceLookup unitSpace) {
        this.configLookup = configLookup;
        this.effectChain = effectChain;
        this.unitSpace = unitSpace;
    }

    public GoodsMutationResult buyGoods(Hero hero, int itemTypeId) {
        if (hero == null || itemTypeId <= 0) {
            return GoodsMutationResult.noop();
        }

        UnitConfigManager cfgMgr = configLookup.getUnitConfig();
        GoodsBuyPlan buyPlan = cfgMgr.buildGoodsBuyPlan(hero, itemTypeId);
        if (buyPlan == null || buyPlan.originalGoods == null || buyPlan.finalGoods == null) {
            return GoodsMutationResult.noop();
        }
        if (hero.isDead() && !buyPlan.originalGoods.canBuyWhenDead) {
            return GoodsMutationResult.noop();
        }

        Set<Integer> consumeSlots = buyPlan.consumeSlots == null
            ? new HashSet<>()
            : new HashSet<>(buyPlan.consumeSlots);
        if (hasGoodsUniqueConflict(hero, buyPlan.finalGoods, consumeSlots)) {
            return GoodsMutationResult.noop();
        }

        int insertSlot = resolveBuyGoodsInsertSlot(hero, buyPlan.finalGoods, consumeSlots);
        if (insertSlot < 0) {
            return GoodsMutationResult.noop();
        }

        int cost = Math.max(0, buyPlan.consumeCp);
        GoodsCostType costType = GoodsCostType.fromCode(buyPlan.cpCostType);
        if (!consumeBuyGoodsCp(hero, costType, cost)) {
            return GoodsMutationResult.noop();
        }

        if (buyPlan.consumeSlots != null) {
            for (Integer slot : buyPlan.consumeSlots) {
                if (slot != null) {
                    decreaseGoodsInSlot(hero, slot, GoodsDecreaseReason.COMPOSE);
                }
            }
        }

        insertBoughtGoods(hero, insertSlot, buyPlan.finalGoods, buyPlan.composed);

        if (buyPlan.finalGoods.usedAfterBuyed) {
            boolean used = tryAutoUseBoughtGoods(hero, buyPlan.finalGoods);
            if (used && buyPlan.finalGoods.usedDestroy) {
                decreaseGoodsInSlot(hero, insertSlot, GoodsDecreaseReason.USE);
            }
        }

        return GoodsMutationResult.changed(cost > 0, true, true);
    }

    public GoodsMutationResult sellGoods(Hero hero, int goodsPos) {
        if (hero == null || goodsPos < 0 || goodsPos >= HeroUtils.getGoodsSlotSize(hero)) {
            return GoodsMutationResult.noop();
        }

        int goodsTypeId = HeroUtils.getGoodsTypeIdAt(hero, goodsPos);
        int goodsCount = HeroUtils.getGoodsCountAt(hero, goodsPos);
        if (goodsTypeId <= 0 || goodsCount <= 0) {
            return GoodsMutationResult.noop();
        }

        GoodsBuyConfig goodsCfg = configLookup.getUnitConfig().getGoodsBuyConfig(goodsTypeId);
        if (goodsCfg == null) {
            return GoodsMutationResult.noop();
        }
        if (hero.isDead() && !goodsCfg.canBuyWhenDead) {
            return GoodsMutationResult.noop();
        }

        int refundCp = Math.max(0, goodsCfg.cpCost) / 2;
        GoodsCostType costType = GoodsCostType.fromCode(goodsCfg.cpCostType);
        if (refundCp > 0 && !grantGoodsCp(hero, costType, refundCp)) {
            return GoodsMutationResult.noop();
        }

        decreaseGoodsInSlot(hero, goodsPos, GoodsDecreaseReason.SELL);
        return GoodsMutationResult.changed(refundCp > 0, true, true);
    }

    public GoodsMutationResult moveGoods(Hero hero, int fromPos, int toPos) {
        if (hero == null
            || fromPos < 0
            || toPos < 0
            || fromPos >= HeroUtils.getGoodsSlotSize(hero)
            || toPos >= HeroUtils.getGoodsSlotSize(hero)
            || fromPos == toPos) {
            return GoodsMutationResult.noop();
        }
        if (!HeroUtils.hasGoodsAt(hero, fromPos)) {
            return GoodsMutationResult.noop();
        }

        GameUnitUtils.getBehaviorAccess(hero).swapGoodsSlots(hero, fromPos, toPos);
        return GoodsMutationResult.changed(false, true, false);
    }

    public GoodsUseResult useGoods(Hero hero, int goodsPos) {
        if (hero == null || hero.isDead() || goodsPos < 0 || goodsPos >= HeroUtils.getGoodsSlotSize(hero)) {
            return GoodsUseResult.noop();
        }

        int skillId = HeroUtils.getGoodsSkillIdAt(hero, goodsPos);
        if (skillId <= 0 || !HeroUtils.hasGoodsAt(hero, goodsPos)
            || HeroUtils.isGoodsInvalidButNotDestroyAt(hero, goodsPos)) {
            return GoodsUseResult.noop();
        }

        decreaseGoodsInSlot(hero, goodsPos, GoodsDecreaseReason.USE);
        return GoodsUseResult.changed(skillId, true, true);
    }

    private boolean consumeBuyGoodsCp(Hero hero, GoodsCostType costType, int cost) {
        if (hero == null || cost < 0) {
            return false;
        }
        if (cost == 0) {
            return costType != GoodsCostType.INVALID;
        }

        var switchKey = costType;
        if (switchKey == GoodsCostType.PERSONAL) {
            return hero.getPersonalCp() >= cost
                && GameUnitUtils.getCombatAccess(hero).changePersonalCp(hero, -cost);
        } else if (switchKey == GoodsCostType.TEAM) {
            return hero.getTeamCp() >= cost && GameUnitUtils.getCombatAccess(hero).changeTeamCp(hero, -cost);
        }
        return false;
    }

    private boolean grantGoodsCp(Hero hero, GoodsCostType costType, int amount) {
        if (hero == null || amount < 0) {
            return false;
        }
        if (amount == 0) {
            return true;
        }

        var switchKey = costType;
        if (switchKey == GoodsCostType.PERSONAL) {
            return GameUnitUtils.getCombatAccess(hero).changePersonalCp(hero, amount);
        } else if (switchKey == GoodsCostType.TEAM) {
            return GameUnitUtils.getCombatAccess(hero).changeTeamCp(hero, amount);
        }
        return false;
    }

    private boolean hasGoodsUniqueConflict(Hero hero,
        GoodsBuyConfig finalGoods,
        Set<Integer> consumeSlots) {
        if (hero == null || finalGoods == null) {
            return true;
        }

        for (int i = 0; i < HeroUtils.getGoodsSlotSize(hero); i++) {
            int projectedCount = getProjectedGoodsCount(hero, i, consumeSlots);
            if (projectedCount <= 0) {
                continue;
            }

            int projectedTypeId = HeroUtils.getGoodsTypeIdAt(hero, i);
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

    private int resolveBuyGoodsInsertSlot(Hero hero,
        GoodsBuyConfig finalGoods,
        Set<Integer> consumeSlots) {
        if (hero == null || finalGoods == null) {
            return -1;
        }

        int finalSpecialFlag = resolveGoodsSpecialFlag(finalGoods);
        int maxOverlap = Math.max(1, finalGoods.overlapTimes);
        for (int i = 0; i < HeroUtils.getGoodsSlotSize(hero); i++) {
            int projectedCount = getProjectedGoodsCount(hero, i, consumeSlots);
            if (projectedCount <= 0) {
                continue;
            }
            if (HeroUtils.getGoodsTypeIdAt(hero, i) == finalGoods.goodsTypeId
                && HeroUtils.getGoodsSpecialFlagAt(hero, i) == HeroConsts.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL
                && finalSpecialFlag == HeroConsts.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL
                && projectedCount < maxOverlap) {
                return i;
            }
        }

        for (int i = 0; i < HeroUtils.getGoodsSlotSize(hero); i++) {
            if (getProjectedGoodsCount(hero, i, consumeSlots) <= 0) {
                return i;
            }
        }
        return -1;
    }

    private int getProjectedGoodsCount(Hero hero, int slot, Set<Integer> consumeSlots) {
        if (hero == null || slot < 0 || slot >= HeroUtils.getGoodsSlotSize(hero)) {
            return 0;
        }
        int currentCount = HeroUtils.getGoodsCountAt(hero, slot);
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

    private void insertBoughtGoods(Hero hero, int slot, GoodsBuyConfig goodsCfg, boolean composed) {
        if (hero == null || goodsCfg == null || slot < 0 || slot >= HeroUtils.getGoodsSlotSize(hero)) {
            return;
        }

        int currentCount = HeroUtils.getGoodsCountAt(hero, slot);
        int currentTypeId = HeroUtils.getGoodsTypeIdAt(hero, slot);
        int currentSpecialFlag = HeroUtils.getGoodsSpecialFlagAt(hero, slot);
        int newSpecialFlag = resolveGoodsSpecialFlag(goodsCfg);
        int newSkillId = resolveGoodsSkillId(goodsCfg);
        int maxOverlap = Math.max(1, goodsCfg.overlapTimes);
        if (currentCount > 0
            && currentTypeId == goodsCfg.goodsTypeId
            && currentSpecialFlag == HeroConsts.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL
            && newSpecialFlag == HeroConsts.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL) {
            HeroGoodsSlotUtils.setGoodsSlot(hero,
                slot,
                goodsCfg.goodsTypeId,
                newSkillId,
                Math.min(maxOverlap, currentCount + 1),
                composed,
                HeroConsts.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL);
            GameUnitUtils.getBehaviorAccess(hero).resetGoodsStateAt(hero, slot);
            applyGoodsRuntimeOnInsert(hero, goodsCfg);
            return;
        }
        HeroGoodsSlotUtils.setGoodsSlot(hero, slot,
            goodsCfg.goodsTypeId,
            newSkillId,
            resolveBoughtGoodsCount(goodsCfg),
            composed,
            newSpecialFlag);
        GameUnitUtils.getBehaviorAccess(hero).resetGoodsStateAt(hero, slot);
        applyGoodsRuntimeOnInsert(hero, goodsCfg);
    }

    private void applyGoodsRuntimeOnInsert(Hero hero, GoodsBuyConfig goodsCfg) {
        applyGoodsEffects(hero, goodsCfg, true);
        mountGoodsPassiveSkills(hero, goodsCfg);
    }

    private void mountGoodsPassiveSkills(Hero hero, GoodsBuyConfig goodsCfg) {
        if (hero == null || goodsCfg == null || goodsCfg.passiveSkillIds == null
            || goodsCfg.passiveSkillIds.isEmpty()) {
            return;
        }
        for (Integer passiveSkillId : goodsCfg.passiveSkillIds) {
            if (passiveSkillId == null || passiveSkillId <= 0
                || HeroUtils.getGoodsPassiveUniqueId(hero, passiveSkillId) > 0) {
                continue;
            }
            long uniqueId =
                effectChain.getPassiveSkillManager().addPassiveSkill(hero, passiveSkillId, System.currentTimeMillis());
            if (uniqueId > 0) {
                GameUnitUtils.getBehaviorAccess(hero).bindGoodsPassiveUniqueId(hero, passiveSkillId, uniqueId);
            }
        }
    }

    private void unmountGoodsPassiveSkills(Hero hero, GoodsBuyConfig goodsCfg) {
        if (hero == null || goodsCfg == null || goodsCfg.passiveSkillIds == null
            || goodsCfg.passiveSkillIds.isEmpty()) {
            return;
        }
        for (Integer passiveSkillId : goodsCfg.passiveSkillIds) {
            if (passiveSkillId == null || passiveSkillId <= 0 || hasRemainingGoodsPassive(hero, passiveSkillId)) {
                continue;
            }
            long uniqueId = GameUnitUtils.getBehaviorAccess(hero).unbindGoodsPassiveUniqueId(hero, passiveSkillId);
            if (uniqueId > 0) {
                effectChain.getPassiveSkillManager().removePassiveSkill(uniqueId);
            }
        }
    }

    private boolean hasRemainingGoodsPassive(Hero hero, int passiveSkillId) {
        if (hero == null || passiveSkillId <= 0) {
            return false;
        }
        for (int i = 0; i < HeroUtils.getGoodsSlotSize(hero); i++) {
            if (!HeroUtils.hasGoodsAt(hero, i)) {
                continue;
            }
            GoodsBuyConfig slotCfg =
                configLookup.getUnitConfig().getGoodsBuyConfig(HeroUtils.getGoodsTypeIdAt(hero, i));
            if (slotCfg != null && slotCfg.passiveSkillIds != null
                && slotCfg.passiveSkillIds.contains(passiveSkillId)) {
                return true;
            }
        }
        return false;
    }

    private void applyGoodsEffects(Hero hero, GoodsBuyConfig goodsCfg, boolean add) {
        if (hero == null || goodsCfg == null || goodsCfg.effects == null || goodsCfg.effects.isEmpty()) {
            return;
        }
        for (GoodsEffectConfig effectCfg : goodsCfg.effects) {
            if (effectCfg == null || effectCfg.attrType <= 0) {
                continue;
            }
            var switchKey = effectCfg.attrType;
            if (switchKey == 5) {
                hero.setPhysicalAttack(hero.getPhysicalAttack() + signedGoodsEffectDelta(effectCfg.value, add));
            } else if (switchKey == 6) {
                hero.setMagicAttack(hero.getMagicAttack() + signedGoodsEffectDelta(effectCfg.value, add));
            } else if (switchKey == 7) {
                hero.setPhysicalDefense(hero.getPhysicalDefense() + signedGoodsEffectDelta(effectCfg.value, add));
            } else if (switchKey == 8) {
                hero.setMagicDefense(hero.getMagicDefense() + signedGoodsEffectDelta(effectCfg.value, add));
            } else if (switchKey == 9) {
                GameUnitUtils.getCombatAccess(hero).addMoveSpeed(hero,
                signedGoodsEffectDelta(effectCfg.value, add));
            } else if (switchKey == 10) {
                GameUnitUtils.getCombatAccess(hero).addAttackSpeed(hero,
                signedGoodsEffectDelta(effectCfg.value, add));
            } else if (switchKey == 11) {
                GameUnitUtils.getCombatAccess(hero).modifyAttribute(hero, AttributeType.MAX_HEALTH,
                signedGoodsEffectDelta(effectCfg.value, add));
            } else if (switchKey == 12) {
                GameUnitUtils.getCombatAccess(hero).modifyAttribute(hero, AttributeType.MAX_MANA,
                signedGoodsEffectDelta(effectCfg.value, add));
            } else if (switchKey == 13) {
                GameUnitUtils.getCombatAccess(hero).modifyAttribute(hero,
                AttributeType.HEALTH_RECOVER_RATE,
                signedGoodsEffectDelta(effectCfg.value, add));
            } else if (switchKey == 14) {
                GameUnitUtils.getCombatAccess(hero).modifyAttribute(hero, AttributeType.MANA_RECOVER_RATE,
                signedGoodsEffectDelta(effectCfg.value, add));
            } else if (switchKey == 20) {
                GameUnitUtils.setLifeSteal(hero,
                GameUnitUtils.getLifeStealPermilleInt(hero)
                + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
            } else if (switchKey == 23) {
                GameUnitUtils.setCritRate(hero,
                hero.getCritRate() + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
            } else if (switchKey == 24) {
                GameUnitUtils.setCritDamage(hero,
                hero.getCritDamage() + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
            } else if (switchKey == 30) {
                GameUnitUtils.setArmorPenetration(hero,
                hero.getArmorPenetration() + signedGoodsEffectDelta(effectCfg.value, add));
            } else if (switchKey == 31) {
                GameUnitUtils.setArmorPenetrationPercentPermille(hero,
                hero.getArmorPenetrationPercentPermille()
                + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
            } else if (switchKey == 32) {
                GameUnitUtils.setMagicPenetration(hero,
                hero.getMagicPenetration() + signedGoodsEffectDelta(effectCfg.value, add));
            } else if (switchKey == 33) {
                GameUnitUtils.setMagicPenetrationPercentPermille(hero,
                hero.getMagicPenetrationPercentPermille()
                + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
            } else if (switchKey == 34) {
                GameUnitUtils.setCooldownReducePermille(hero,
                hero.getCooldownReducePermille() + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
            } else if (switchKey == 35) {
                GameUnitUtils.setPhysicalDamageReduceRate(hero,
                hero.getPhysicalDamageReduceRate() + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
            } else if (switchKey == 36) {
                GameUnitUtils.setMagicDamageReduceRate(hero,
                hero.getMagicDamageReduceRate() + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
            } else if (switchKey == 37) {
                GameUnitUtils.setTrueDamageReduceRate(hero,
                hero.getTrueDamageReduceRate() + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
            } else if (switchKey == 38) {
                GameUnitUtils.setPhysicalDamageReduceNum(hero,
                hero.getPhysicalDamageReduceNum() + signedGoodsEffectDelta(effectCfg.value, add));
            } else if (switchKey == 39) {
                GameUnitUtils.setMagicDamageReduceNum(hero,
                hero.getMagicDamageReduceNum() + signedGoodsEffectDelta(effectCfg.value, add));
            } else if (switchKey == 40) {
                GameUnitUtils.setTrueDamageReduceNum(hero,
                hero.getTrueDamageReduceNum() + signedGoodsEffectDelta(effectCfg.value, add));
            } else if (switchKey == 41) {
                GameUnitUtils.setSpellVamp(hero,
                GameUnitUtils.getSpellVampPermilleInt(hero)
                + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
            }
        }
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

    private void decreaseGoodsInSlot(Hero hero, int slot, GoodsDecreaseReason reason) {
        if (hero == null || slot < 0 || slot >= HeroUtils.getGoodsSlotSize(hero) || !HeroUtils.hasGoodsAt(hero, slot)) {
            return;
        }

        int currentCount = HeroUtils.getGoodsCountAt(hero, slot);
        int currentTypeId = HeroUtils.getGoodsTypeIdAt(hero, slot);
        int currentSkillId = HeroUtils.getGoodsSkillIdAt(hero, slot);
        int specialFlag = HeroUtils.getGoodsSpecialFlagAt(hero, slot);
        GoodsBuyConfig goodsCfg = configLookup.getUnitConfig().getGoodsBuyConfig(currentTypeId);

        if (reason == GoodsDecreaseReason.USE) {
            if (specialFlag == HeroConsts.GOODS_SPECIFICA_FLAG_INVALID_BUT_NOT_DESTORY) {
                return;
            }
            if (specialFlag == HeroConsts.GOODS_SPECIFICA_FLAG_INFINITE_USE) {
                HeroUtils.setGoodsComposedAt(hero, slot, false);
                GameUnitUtils.getBehaviorAccess(hero).resetGoodsStateAt(hero, slot);
                return;
            }
        }

        if (specialFlag != HeroConsts.GOODS_SPECIFICA_FLAG_INFINITE_USE) {
            applyGoodsEffects(hero, goodsCfg, false);
        }

        boolean clearSlot = specialFlag != HeroConsts.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL || currentCount <= 1;
        if (clearSlot) {
            GameUnitUtils.getBehaviorAccess(hero).clearGoodsSlot(hero, slot);
            unmountGoodsPassiveSkills(hero, goodsCfg);
            return;
        }

        HeroGoodsSlotUtils.setGoodsSlot(hero, slot,
            currentTypeId,
            currentSkillId,
            currentCount - 1,
            false,
            HeroConsts.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL);
        GameUnitUtils.getBehaviorAccess(hero).resetGoodsStateAt(hero, slot);
    }

    private boolean tryAutoUseBoughtGoods(Hero hero, GoodsBuyConfig goodsCfg) {
        if (hero == null || goodsCfg == null || goodsCfg.skillId <= 0) {
            return false;
        }

        var skillManager = unitSpace.getSkillManager(hero.getObjectId());
        return skillManager != null && skillManager.startCastSkill(
            goodsCfg.skillId,
            hero,
            (float) hero.getPosX(),
            (float) hero.getPosY(),
            (float) hero.getPosZ(),
            System.currentTimeMillis());
    }
}
