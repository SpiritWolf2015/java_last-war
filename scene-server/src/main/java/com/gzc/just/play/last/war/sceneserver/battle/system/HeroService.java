package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.ai.HeroRobotAiState;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroWriteDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.HeroConsts;

/**
 * 英雄贫血化迁出的就近业务工具：承载购买复活、物品槽位、吸附槽与 Fury 运行态逻辑。
 *
 * <p>D3 子批把 {@link Hero} 上的派生/带逻辑实例方法迁到本工具类，方法以首参显式接收
 * 英雄实例，通过 Lombok 生成的裸访问器读写字段，逻辑与迁出前逐字一致。
 * {@link Hero} 仅保留字段、构造器、常量与 Lombok 注解。
 */
@BattleScope
public class HeroService implements InBattleService {
    @Inject
    public HeroService() {
    }

    /** 设置复活时长（毫秒），非负值钳制。 */
    public static void setReliveTimeMillis(Hero hero, long reliveTimeMillis) {
        HeroWriteDao.setReliveTimeMillis(hero, Math.max(0L, reliveTimeMillis));
    }

    /** 写入英雄出生点与朝向。 */
    public static void setBornPos(Hero hero, double x, double y, double z, double angle) {
        HeroWriteDao.setBornX(hero, x);
        HeroWriteDao.setBornY(hero, y);
        HeroWriteDao.setBornZ(hero, z);
        HeroWriteDao.setBornAngle(hero, angle);
        HeroWriteDao.setBornPosInitialized(hero, true);
    }

    /** 可用于购买复活的宝石余额。 */
    public static int getAvailableGemsForReborn(Hero hero) {
        return Math.max(0, hero.getGems() - hero.getDiamondUsed());
    }

    /** 当前档位的购买复活价格。 */
    public static int getBuyRebornCost(Hero hero) {
        if (hero.getHeroRebornTimes() <= 0) {
            return 0;
        }
        var switchKey = hero.getBuyRebornTimes();
        if (switchKey == 1) {
            return hero.getVipLevel() > 0 ? HeroConsts.VIP_FIRST_BUY_REBORN_COST : HeroConsts.FIRST_BUY_REBORN_COST;
        } else if (switchKey == 2) {
            return HeroConsts.SECOND_BUY_REBORN_COST;
        } else if (switchKey == 3) {
            return HeroConsts.THIRD_BUY_REBORN_COST;
        }
        return 0;
    }

    /** 是否允许以给定价格购买复活。 */
    public static boolean canBuyRebornWithCost(Hero hero, int cost) {
        return hero.isDead()
            && hero.getHeroRebornTimes() > 0
            && cost > 0
            && getAvailableGemsForReborn(hero) >= cost;
    }

    /** 物品槽位数量。 */
    public static int getGoodsSlotSize(Hero hero) {
        return hero.getGoodsTypeIds().length;
    }

    /** 指定槽位是否有有效物品。 */
    public static boolean hasGoodsAt(Hero hero, int pos) {
        return pos >= 0 && pos < hero.getGoodsTypeIds().length
            && hero.getGoodsTypeIds()[pos] > 0 && hero.getGoodsCounts()[pos] > 0;
    }

    /** 指定槽位的物品类型 ID。 */
    public static int getGoodsTypeIdAt(Hero hero, int pos) {
        if (pos < 0 || pos >= hero.getGoodsTypeIds().length) {
            return 0;
        }
        return hero.getGoodsTypeIds()[pos];
    }

    /** 指定槽位的物品技能 ID。 */
    public static int getGoodsSkillIdAt(Hero hero, int pos) {
        if (pos < 0 || pos >= hero.getGoodsSkillIds().length) {
            return 0;
        }
        return hero.getGoodsSkillIds()[pos];
    }

    /** 指定槽位的物品数量。 */
    public static int getGoodsCountAt(Hero hero, int pos) {
        if (pos < 0 || pos >= hero.getGoodsCounts().length) {
            return 0;
        }
        return hero.getGoodsCounts()[pos];
    }

    /** 指定槽位的通知数量（无限使用返回负标记）。 */
    public static int getGoodsNotifyCountAt(Hero hero, int pos) {
        if (pos < 0 || pos >= hero.getGoodsCounts().length) {
            return 0;
        }
        if (hero.getGoodsSpecialFlags()[pos] == HeroConsts.GOODS_SPECIFICA_FLAG_INFINITE_USE) {
            return HeroConsts.GOODS_SPECIFICA_FLAG_INFINITE_USE;
        }
        return hero.getGoodsCounts()[pos];
    }

    /** 指定槽位的特殊标记。 */
    public static int getGoodsSpecialFlagAt(Hero hero, int pos) {
        if (pos < 0 || pos >= hero.getGoodsSpecialFlags().length) {
            return HeroConsts.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL;
        }
        return hero.getGoodsSpecialFlags()[pos];
    }

    /** 指定槽位是否无限使用。 */
    public static boolean isGoodsInfiniteUseAt(Hero hero, int pos) {
        return getGoodsSpecialFlagAt(hero, pos) == HeroConsts.GOODS_SPECIFICA_FLAG_INFINITE_USE;
    }

    /** 指定槽位是否失效但未销毁。 */
    public static boolean isGoodsInvalidButNotDestroyAt(Hero hero, int pos) {
        return getGoodsSpecialFlagAt(hero, pos) == HeroConsts.GOODS_SPECIFICA_FLAG_INVALID_BUT_NOT_DESTORY;
    }

    /** 指定槽位是否已合成。 */
    public static boolean isGoodsComposedAt(Hero hero, int pos) {
        if (pos < 0 || pos >= hero.getGoodsComposedFlags().length) {
            return false;
        }
        return hero.getGoodsComposedFlags()[pos] && hasGoodsAt(hero, pos);
    }

    /** 指定槽位的物品运行态。 */
    public static int getGoodsStateAt(Hero hero, int pos) {
        if (pos < 0 || pos >= hero.getGoodsStates().length) {
            return HeroConsts.GOODS_STATE_FREE;
        }
        return hero.getGoodsStates()[pos];
    }

    /** 指定槽位的运行态起始时间。 */
    public static long getGoodsStateBeginTimeMillisAt(Hero hero, int pos) {
        if (pos < 0 || pos >= hero.getGoodsStateBeginTimeMillis().length) {
            return 0L;
        }
        return hero.getGoodsStateBeginTimeMillis()[pos];
    }

    /** 指定被动技能对应的物品运行态唯一 ID。 */
    public static long getGoodsPassiveUniqueId(Hero hero, int passiveSkillId) {
        if (passiveSkillId <= 0) {
            return 0L;
        }
        return hero.getGoodsPassiveUniqueIds().getOrDefault(passiveSkillId, 0L);
    }

    /** 设置指定槽位的合成展示态。 */
    public static void setGoodsComposedAt(Hero hero, int pos, boolean ifComposed) {
        if (pos < 0 || pos >= hero.getGoodsComposedFlags().length) {
            return;
        }
        hero.getGoodsComposedFlags()[pos] = ifComposed && hasGoodsAt(hero, pos);
    }

    /** 设置指定槽位的物品运行态及起始时间。 */
    public static void setGoodsStateAt(Hero hero, int pos, int state, long stateBeginTimeMillis) {
        if (pos < 0 || pos >= hero.getGoodsStates().length) {
            return;
        }
        hero.getGoodsStates()[pos] = Math.max(0, state);
        hero.getGoodsStateBeginTimeMillis()[pos] = Math.max(0L, stateBeginTimeMillis);
    }

    /** 指定吸附槽位的怪物类型 ID。 */
    public static int getAbsorbMonsterTypeId(Hero hero, int slot) {
        var switchKey = slot;
        if (switchKey == 0) {
            return hero.getAbsorbMonsterTypeId1();
        } else if (switchKey == 1) {
            return hero.getAbsorbMonsterTypeId2();
        }
        return 0;
    }

    /** 指定吸附槽位的技能 ID。 */
    public static int getAbsorbSkillId(Hero hero, int slot) {
        var switchKey = slot;
        if (switchKey == 0) {
            return hero.getAbsorbSkillId1();
        } else if (switchKey == 1) {
            return hero.getAbsorbSkillId2();
        }
        return 0;
    }

    /** 写入指定吸附槽位的怪物类型与技能。 */
    public static void setAbsorbSlot(Hero hero, int slot, int monsterTypeId, int skillId) {
        monsterTypeId = Math.max(0, monsterTypeId);
        skillId = Math.max(0, skillId);
        if (slot == 0) {
            HeroWriteDao.setAbsorbMonsterTypeId1(hero, monsterTypeId);
            HeroWriteDao.setAbsorbSkillId1(hero, skillId);
        } else if (slot == 1) {
            HeroWriteDao.setAbsorbMonsterTypeId2(hero, monsterTypeId);
            HeroWriteDao.setAbsorbSkillId2(hero, skillId);
        }
    }

    /** Fury 当前值（未初始化时沿用 mana 近似）。 */
    public static int furyValueOf(Hero hero) {
        return hero.isFuryRuntimeInitialized()
            ? Math.max(0, hero.getFuryValue())
            : Math.max(0, hero.getCurrentMana());
    }

    /** 设置 Fury 当前值并联动状态。 */
    public static void setCurrentFuryValue(Hero hero, int furyValue) {
        HeroWriteDao.setFuryRuntimeInitialized(hero, true);
        int maxFuryValue = getMaxFuryValue(hero);
        if (maxFuryValue > 0) {
            HeroWriteDao.setFuryValue(hero, Math.max(0, Math.min(maxFuryValue, furyValue)));
        } else {
            HeroWriteDao.setFuryValue(hero, Math.max(0, furyValue));
        }
        if (!isFuryRunState(hero)) {
            HeroWriteDao.setFuryState(hero,
                hasFullFuryValue(hero) ? HeroConsts.FURY_STATE_FULL : HeroConsts.FURY_STATE_NULL);
        }
    }

    /** Fury 上限（取最大 mana）。 */
    public static int getMaxFuryValue(Hero hero) {
        return Math.max(0, hero.getMaxMana());
    }

    /** Fury 是否已满。 */
    public static boolean hasFullFuryValue(Hero hero) {
        int maxFuryValue = getMaxFuryValue(hero);
        int currentFuryValue = furyValueOf(hero);
        return (maxFuryValue > 0) ? (currentFuryValue >= maxFuryValue) : (currentFuryValue > 0);
    }

    /** 计算 Fury 三态（Null/Full/Run）。 */
    public static int getFuryState(Hero hero) {
        if (isFuryRunState(hero)) {
            return HeroConsts.FURY_STATE_RUN;
        }
        return hasFullFuryValue(hero) ? HeroConsts.FURY_STATE_FULL : HeroConsts.FURY_STATE_NULL;
    }

    /** 设置 Fury 状态并联动数值与计时。 */
    public static void setFuryState(Hero hero, int furyState) {
        HeroWriteDao.setFuryRuntimeInitialized(hero, true);
        int normalizedState = normalizeFuryState(furyState);
        HeroWriteDao.setFuryState(hero, normalizedState);
        if (normalizedState == HeroConsts.FURY_STATE_RUN) {
            HeroWriteDao.setFuryValue(hero, 0);
            return;
        }
        HeroWriteDao.setFuryRunStartTimeMillis(hero, 0L);
        if (normalizedState == HeroConsts.FURY_STATE_NULL) {
            HeroWriteDao.setFuryValue(hero, 0);
            return;
        }
        int maxFuryValue = getMaxFuryValue(hero);
        HeroWriteDao.setFuryValue(hero, maxFuryValue > 0 ? maxFuryValue : Math.max(1, hero.getFuryValue()));
    }

    /** 是否处于 Fury Run 状态。 */
    public static boolean isFuryRunState(Hero hero) {
        return hero.getFuryState() == HeroConsts.FURY_STATE_RUN;
    }

    /** 切换 Fury Run 状态。 */
    public static void setFuryRunState(Hero hero, boolean furyRunState) {
        if (furyRunState) {
            setFuryState(hero, HeroConsts.FURY_STATE_RUN);
            return;
        }
        HeroWriteDao.setFuryRunStartTimeMillis(hero, 0L);
        if (!hero.isFuryRuntimeInitialized()) {
            HeroWriteDao.setFuryState(hero, HeroConsts.FURY_STATE_NULL);
            return;
        }
        HeroWriteDao.setFuryState(hero,
            hasFullFuryValue(hero) ? HeroConsts.FURY_STATE_FULL : HeroConsts.FURY_STATE_NULL);
    }

    /** 将输入状态归一到 Null/Full/Run 三态。 */
    private static int normalizeFuryState(int furyState) {
        var switchKey = furyState;
        if (switchKey == HeroConsts.FURY_STATE_FULL) {
            return HeroConsts.FURY_STATE_FULL;
        } else if (switchKey == HeroConsts.FURY_STATE_RUN) {
            return HeroConsts.FURY_STATE_RUN;
        }
        return HeroConsts.FURY_STATE_NULL;
    }

    /** 对齐 C++ NotifyHeroInfo.fury 的三态回传。 */
    public static int getHeroInfoFuryFlag(Hero hero) {
        return getFuryState(hero);
    }

    /** 是否由机器人 AI 驱动。 */
    public static boolean isAiControlled(Hero hero) {
        return hero.getHeroAi() instanceof HeroRobotAiState;
    }

    /** 调试展示串，格式与原 {@code Hero.toString()} 保持一致。 */
    public static String toDebugString(Hero hero) {
        return String.format("Hero{id=%d, userId=%d, heroId=%d, heroName=%s, nickname=%s, level=%d, " +
            "hp=%d/%d, gold=%d, killStreak=%d, alive=%b, dead=%b}",
            hero.getObjectId(), hero.getUserId(), hero.getHeroTypeId(), hero.getHeroName(),
            hero.getNickname(), hero.getLevel(), hero.getCurrentHealth(), hero.getMaxHealth(),
            hero.getGold(), hero.getKillStreak(), !hero.isDead(), hero.isDead());
    }
}
