package com.gzc.just.play.last.war.sceneserver.battle.goods;

import java.util.HashSet;
import java.util.Set;

import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * battle 内 goods 规则服务：统一承接 buy/sell/move 的规则执行、槽位变化与 runtime 副作用。
 */
public class BattleGoodsRuleService implements InBattleService {

    private final BattleConfigLookup configLookup;

    private final BattleEffectChainAccess effectChain;

    private final BattleUnitSpaceLookup unitSpace;

    public BattleGoodsRuleService(BattleConfigLookup configLookup,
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
        UnitConfigManager.GoodsBuyPlan buyPlan = cfgMgr.buildGoodsBuyPlan(hero, itemTypeId);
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
        UnitConfigManager.GoodsCostType costType = UnitConfigManager.GoodsCostType.fromCode(buyPlan.cpCostType);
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
        if (hero == null || goodsPos < 0 || goodsPos >= hero.getGoodsSlotSize()) {
            return GoodsMutationResult.noop();
        }

        int goodsTypeId = hero.getGoodsTypeIdAt(goodsPos);
        int goodsCount = hero.getGoodsCountAt(goodsPos);
        if (goodsTypeId <= 0 || goodsCount <= 0) {
            return GoodsMutationResult.noop();
        }

        UnitConfigManager.GoodsBuyConfig goodsCfg = configLookup.getUnitConfig().getGoodsBuyConfig(goodsTypeId);
        if (goodsCfg == null) {
            return GoodsMutationResult.noop();
        }
        if (hero.isDead() && !goodsCfg.canBuyWhenDead) {
            return GoodsMutationResult.noop();
        }

        int refundCp = Math.max(0, goodsCfg.cpCost) / 2;
        UnitConfigManager.GoodsCostType costType = UnitConfigManager.GoodsCostType.fromCode(goodsCfg.cpCostType);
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
            || fromPos >= hero.getGoodsSlotSize()
            || toPos >= hero.getGoodsSlotSize()
            || fromPos == toPos) {
            return GoodsMutationResult.noop();
        }
        if (!hero.hasGoodsAt(fromPos)) {
            return GoodsMutationResult.noop();
        }

        GameUnitService.getBehaviorAccess(hero).swapGoodsSlots(hero, fromPos, toPos);
        return GoodsMutationResult.changed(false, true, false);
    }

    public GoodsUseResult useGoods(Hero hero, int goodsPos) {
        if (hero == null || hero.isDead() || goodsPos < 0 || goodsPos >= hero.getGoodsSlotSize()) {
            return GoodsUseResult.noop();
        }

        int skillId = hero.getGoodsSkillIdAt(goodsPos);
        if (skillId <= 0 || !hero.hasGoodsAt(goodsPos) || hero.isGoodsInvalidButNotDestroyAt(goodsPos)) {
            return GoodsUseResult.noop();
        }

        decreaseGoodsInSlot(hero, goodsPos, GoodsDecreaseReason.USE);
        return GoodsUseResult.changed(skillId, true, true);
    }

    public record GoodsMutationResult(
        boolean success,
        boolean cpChanged,
        boolean goodsChanged,
        boolean heroChanged) {

        public static GoodsMutationResult noop() {
            return new GoodsMutationResult(false, false, false, false);
        }

        public static GoodsMutationResult changed(boolean cpChanged,
            boolean goodsChanged,
            boolean heroChanged) {
            return new GoodsMutationResult(true, cpChanged, goodsChanged, heroChanged);
        }
    }

    public record GoodsUseResult(
        boolean success,
        int skillId,
        boolean goodsChanged,
        boolean heroChanged) {

        public static GoodsUseResult noop() {
            return new GoodsUseResult(false, 0, false, false);
        }

        public static GoodsUseResult changed(int skillId,
            boolean goodsChanged,
            boolean heroChanged) {
            return new GoodsUseResult(true, skillId, goodsChanged, heroChanged);
        }
    }

    private enum GoodsDecreaseReason {

        USE, SELL, COMPOSE
    }

    private boolean consumeBuyGoodsCp(Hero hero, UnitConfigManager.GoodsCostType costType, int cost) {
        if (hero == null || cost < 0) {
            return false;
        }
        if (cost == 0) {
            return costType != UnitConfigManager.GoodsCostType.INVALID;
        }

        return switch (costType) {
            case PERSONAL -> hero.getPersonalCp() >= cost
                && GameUnitService.getCombatAccess(hero).changePersonalCp(hero, -cost);
            case TEAM -> hero.getTeamCp() >= cost && GameUnitService.getCombatAccess(hero).changeTeamCp(hero, -cost);
            default -> false;
        };
    }

    private boolean grantGoodsCp(Hero hero, UnitConfigManager.GoodsCostType costType, int amount) {
        if (hero == null || amount < 0) {
            return false;
        }
        if (amount == 0) {
            return true;
        }

        return switch (costType) {
            case PERSONAL -> GameUnitService.getCombatAccess(hero).changePersonalCp(hero, amount);
            case TEAM -> GameUnitService.getCombatAccess(hero).changeTeamCp(hero, amount);
            default -> false;
        };
    }

    private boolean hasGoodsUniqueConflict(Hero hero,
        UnitConfigManager.GoodsBuyConfig finalGoods,
        Set<Integer> consumeSlots) {
        if (hero == null || finalGoods == null) {
            return true;
        }

        for (int i = 0; i < hero.getGoodsSlotSize(); i++) {
            int projectedCount = getProjectedGoodsCount(hero, i, consumeSlots);
            if (projectedCount <= 0) {
                continue;
            }

            int projectedTypeId = hero.getGoodsTypeIdAt(i);
            if (finalGoods.uniqueId && projectedTypeId == finalGoods.goodsTypeId) {
                return true;
            }
            if (finalGoods.uniqueTypeId <= 0) {
                continue;
            }

            UnitConfigManager.GoodsBuyConfig ownedCfg = configLookup.getUnitConfig().getGoodsBuyConfig(projectedTypeId);
            if (ownedCfg != null && ownedCfg.uniqueTypeId == finalGoods.uniqueTypeId) {
                return true;
            }
        }
        return false;
    }

    private int resolveBuyGoodsInsertSlot(Hero hero,
        UnitConfigManager.GoodsBuyConfig finalGoods,
        Set<Integer> consumeSlots) {
        if (hero == null || finalGoods == null) {
            return -1;
        }

        int finalSpecialFlag = resolveGoodsSpecialFlag(finalGoods);
        int maxOverlap = Math.max(1, finalGoods.overlapTimes);
        for (int i = 0; i < hero.getGoodsSlotSize(); i++) {
            int projectedCount = getProjectedGoodsCount(hero, i, consumeSlots);
            if (projectedCount <= 0) {
                continue;
            }
            if (hero.getGoodsTypeIdAt(i) == finalGoods.goodsTypeId
                && hero.getGoodsSpecialFlagAt(i) == Hero.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL
                && finalSpecialFlag == Hero.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL
                && projectedCount < maxOverlap) {
                return i;
            }
        }

        for (int i = 0; i < hero.getGoodsSlotSize(); i++) {
            if (getProjectedGoodsCount(hero, i, consumeSlots) <= 0) {
                return i;
            }
        }
        return -1;
    }

    private int getProjectedGoodsCount(Hero hero, int slot, Set<Integer> consumeSlots) {
        if (hero == null || slot < 0 || slot >= hero.getGoodsSlotSize()) {
            return 0;
        }
        int currentCount = hero.getGoodsCountAt(slot);
        if (consumeSlots != null && consumeSlots.contains(slot) && currentCount > 0) {
            return currentCount - 1;
        }
        return currentCount;
    }

    private int resolveGoodsSpecialFlag(UnitConfigManager.GoodsBuyConfig goodsCfg) {
        if (goodsCfg == null) {
            return Hero.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL;
        }
        if (goodsCfg.useTimes == Hero.GOODS_SPECIFICA_FLAG_INFINITE_USE) {
            return Hero.GOODS_SPECIFICA_FLAG_INFINITE_USE;
        }
        if (goodsCfg.useTimes <= 0 && !goodsCfg.usedDestroy) {
            return Hero.GOODS_SPECIFICA_FLAG_INVALID_BUT_NOT_DESTORY;
        }
        return Hero.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL;
    }

    private int resolveBoughtGoodsCount(UnitConfigManager.GoodsBuyConfig goodsCfg) {
        if (goodsCfg == null) {
            return 0;
        }
        if (goodsCfg.useTimes > 0) {
            return goodsCfg.useTimes;
        }
        return 1;
    }

    private int resolveGoodsSkillId(UnitConfigManager.GoodsBuyConfig goodsCfg) {
        if (goodsCfg == null) {
            return 0;
        }
        return Math.max(0, goodsCfg.skillId);
    }

    private void insertBoughtGoods(Hero hero, int slot, UnitConfigManager.GoodsBuyConfig goodsCfg, boolean composed) {
        if (hero == null || goodsCfg == null || slot < 0 || slot >= hero.getGoodsSlotSize()) {
            return;
        }

        int currentCount = hero.getGoodsCountAt(slot);
        int currentTypeId = hero.getGoodsTypeIdAt(slot);
        int currentSpecialFlag = hero.getGoodsSpecialFlagAt(slot);
        int newSpecialFlag = resolveGoodsSpecialFlag(goodsCfg);
        int newSkillId = resolveGoodsSkillId(goodsCfg);
        int maxOverlap = Math.max(1, goodsCfg.overlapTimes);
        if (currentCount > 0
            && currentTypeId == goodsCfg.goodsTypeId
            && currentSpecialFlag == Hero.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL
            && newSpecialFlag == Hero.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL) {
            HeroGoodsSlotService.setGoodsSlot(hero,
                slot,
                goodsCfg.goodsTypeId,
                newSkillId,
                Math.min(maxOverlap, currentCount + 1),
                composed,
                Hero.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL);
            GameUnitService.getBehaviorAccess(hero).resetGoodsStateAt(hero, slot);
            applyGoodsRuntimeOnInsert(hero, goodsCfg);
            return;
        }
        HeroGoodsSlotService.setGoodsSlot(hero, slot,
            goodsCfg.goodsTypeId,
            newSkillId,
            resolveBoughtGoodsCount(goodsCfg),
            composed,
            newSpecialFlag);
        GameUnitService.getBehaviorAccess(hero).resetGoodsStateAt(hero, slot);
        applyGoodsRuntimeOnInsert(hero, goodsCfg);
    }

    private void applyGoodsRuntimeOnInsert(Hero hero, UnitConfigManager.GoodsBuyConfig goodsCfg) {
        applyGoodsEffects(hero, goodsCfg, true);
        mountGoodsPassiveSkills(hero, goodsCfg);
    }

    private void mountGoodsPassiveSkills(Hero hero, UnitConfigManager.GoodsBuyConfig goodsCfg) {
        if (hero == null || goodsCfg == null || goodsCfg.passiveSkillIds == null
            || goodsCfg.passiveSkillIds.isEmpty()) {
            return;
        }
        for (Integer passiveSkillId : goodsCfg.passiveSkillIds) {
            if (passiveSkillId == null || passiveSkillId <= 0 || hero.getGoodsPassiveUniqueId(passiveSkillId) > 0) {
                continue;
            }
            long uniqueId =
                effectChain.getPassiveSkillManager().addPassiveSkill(hero, passiveSkillId, System.currentTimeMillis());
            if (uniqueId > 0) {
                GameUnitService.getBehaviorAccess(hero).bindGoodsPassiveUniqueId(hero, passiveSkillId, uniqueId);
            }
        }
    }

    private void unmountGoodsPassiveSkills(Hero hero, UnitConfigManager.GoodsBuyConfig goodsCfg) {
        if (hero == null || goodsCfg == null || goodsCfg.passiveSkillIds == null
            || goodsCfg.passiveSkillIds.isEmpty()) {
            return;
        }
        for (Integer passiveSkillId : goodsCfg.passiveSkillIds) {
            if (passiveSkillId == null || passiveSkillId <= 0 || hasRemainingGoodsPassive(hero, passiveSkillId)) {
                continue;
            }
            long uniqueId = GameUnitService.getBehaviorAccess(hero).unbindGoodsPassiveUniqueId(hero, passiveSkillId);
            if (uniqueId > 0) {
                effectChain.getPassiveSkillManager().removePassiveSkill(uniqueId);
            }
        }
    }

    private boolean hasRemainingGoodsPassive(Hero hero, int passiveSkillId) {
        if (hero == null || passiveSkillId <= 0) {
            return false;
        }
        for (int i = 0; i < hero.getGoodsSlotSize(); i++) {
            if (!hero.hasGoodsAt(i)) {
                continue;
            }
            UnitConfigManager.GoodsBuyConfig slotCfg =
                configLookup.getUnitConfig().getGoodsBuyConfig(hero.getGoodsTypeIdAt(i));
            if (slotCfg != null && slotCfg.passiveSkillIds != null
                && slotCfg.passiveSkillIds.contains(passiveSkillId)) {
                return true;
            }
        }
        return false;
    }

    private void applyGoodsEffects(Hero hero, UnitConfigManager.GoodsBuyConfig goodsCfg, boolean add) {
        if (hero == null || goodsCfg == null || goodsCfg.effects == null || goodsCfg.effects.isEmpty()) {
            return;
        }
        for (UnitConfigManager.GoodsEffectConfig effectCfg : goodsCfg.effects) {
            if (effectCfg == null || effectCfg.attrType <= 0) {
                continue;
            }
            switch (effectCfg.attrType) {
                case 5 ->
                    hero.setPhysicalAttack(hero.getPhysicalAttack() + signedGoodsEffectDelta(effectCfg.value, add));
                case 6 -> hero.setMagicAttack(hero.getMagicAttack() + signedGoodsEffectDelta(effectCfg.value, add));
                case 7 ->
                    hero.setPhysicalDefense(hero.getPhysicalDefense() + signedGoodsEffectDelta(effectCfg.value, add));
                case 8 -> hero.setMagicDefense(hero.getMagicDefense() + signedGoodsEffectDelta(effectCfg.value, add));
                case 9 -> GameUnitService.getCombatAccess(hero).addMoveSpeed(hero,
                    signedGoodsEffectDelta(effectCfg.value, add));
                case 10 -> GameUnitService.getCombatAccess(hero).addAttackSpeed(hero,
                    signedGoodsEffectDelta(effectCfg.value, add));
                case 11 -> GameUnitService.getCombatAccess(hero).modifyAttribute(hero, AttributeType.MAX_HEALTH,
                    signedGoodsEffectDelta(effectCfg.value, add));
                case 12 -> GameUnitService.getCombatAccess(hero).modifyAttribute(hero, AttributeType.MAX_MANA,
                    signedGoodsEffectDelta(effectCfg.value, add));
                case 13 -> GameUnitService.getCombatAccess(hero).modifyAttribute(hero,
                    AttributeType.HEALTH_RECOVER_RATE,
                    signedGoodsEffectDelta(effectCfg.value, add));
                case 14 ->
                    GameUnitService.getCombatAccess(hero).modifyAttribute(hero, AttributeType.MANA_RECOVER_RATE,
                        signedGoodsEffectDelta(effectCfg.value, add));
                case 20 -> GameUnitService.setLifeSteal(hero,
                    GameUnitService.getLifeStealPermilleInt(hero)
                        + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
                case 23 -> GameUnitService.setCritRate(hero,
                    hero.getCritRate() + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
                case 24 -> GameUnitService.setCritDamage(hero,
                    hero.getCritDamage() + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
                case 30 ->
                    GameUnitService.setArmorPenetration(hero,
                        hero.getArmorPenetration() + signedGoodsEffectDelta(effectCfg.value, add));
                case 31 -> GameUnitService.setArmorPenetrationPercentPermille(hero,
                    hero.getArmorPenetrationPercentPermille()
                        + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
                case 32 ->
                    GameUnitService.setMagicPenetration(hero,
                        hero.getMagicPenetration() + signedGoodsEffectDelta(effectCfg.value, add));
                case 33 -> GameUnitService.setMagicPenetrationPercentPermille(hero,
                    hero.getMagicPenetrationPercentPermille()
                        + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
                case 34 -> GameUnitService.setCooldownReducePermille(hero,
                    hero.getCooldownReducePermille() + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
                case 35 -> GameUnitService.setPhysicalDamageReduceRate(hero,
                    hero.getPhysicalDamageReduceRate() + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
                case 36 -> GameUnitService.setMagicDamageReduceRate(hero,
                    hero.getMagicDamageReduceRate() + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
                case 37 -> GameUnitService.setTrueDamageReduceRate(hero,
                    hero.getTrueDamageReduceRate() + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
                case 38 -> GameUnitService.setPhysicalDamageReduceNum(hero,
                    hero.getPhysicalDamageReduceNum() + signedGoodsEffectDelta(effectCfg.value, add));
                case 39 -> GameUnitService.setMagicDamageReduceNum(hero,
                    hero.getMagicDamageReduceNum() + signedGoodsEffectDelta(effectCfg.value, add));
                case 40 -> GameUnitService.setTrueDamageReduceNum(hero,
                    hero.getTrueDamageReduceNum() + signedGoodsEffectDelta(effectCfg.value, add));
                case 41 -> GameUnitService.setSpellVamp(hero,
                    GameUnitService.getSpellVampPermilleInt(hero)
                        + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
                default -> {
                }
            }
        }
    }

    private int resolveGoodsRateDelta(UnitConfigManager.GoodsEffectConfig effectCfg) {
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
        if (hero == null || slot < 0 || slot >= hero.getGoodsSlotSize() || !hero.hasGoodsAt(slot)) {
            return;
        }

        int currentCount = hero.getGoodsCountAt(slot);
        int currentTypeId = hero.getGoodsTypeIdAt(slot);
        int currentSkillId = hero.getGoodsSkillIdAt(slot);
        int specialFlag = hero.getGoodsSpecialFlagAt(slot);
        UnitConfigManager.GoodsBuyConfig goodsCfg = configLookup.getUnitConfig().getGoodsBuyConfig(currentTypeId);

        if (reason == GoodsDecreaseReason.USE) {
            if (specialFlag == Hero.GOODS_SPECIFICA_FLAG_INVALID_BUT_NOT_DESTORY) {
                return;
            }
            if (specialFlag == Hero.GOODS_SPECIFICA_FLAG_INFINITE_USE) {
                hero.setGoodsComposedAt(slot, false);
                GameUnitService.getBehaviorAccess(hero).resetGoodsStateAt(hero, slot);
                return;
            }
        }

        if (specialFlag != Hero.GOODS_SPECIFICA_FLAG_INFINITE_USE) {
            applyGoodsEffects(hero, goodsCfg, false);
        }

        boolean clearSlot = specialFlag != Hero.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL || currentCount <= 1;
        if (clearSlot) {
            GameUnitService.getBehaviorAccess(hero).clearGoodsSlot(hero, slot);
            unmountGoodsPassiveSkills(hero, goodsCfg);
            return;
        }

        HeroGoodsSlotService.setGoodsSlot(hero, slot,
            currentTypeId,
            currentSkillId,
            currentCount - 1,
            false,
            Hero.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL);
        GameUnitService.getBehaviorAccess(hero).resetGoodsStateAt(hero, slot);
    }

    private boolean tryAutoUseBoughtGoods(Hero hero, UnitConfigManager.GoodsBuyConfig goodsCfg) {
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
