package com.gzc.just.play.last.war.sceneserver.process;

import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroServiceAccess;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.HeroConsts;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessHeroQueryDao;

/**
 * 英雄道具槽写入规则服务：无状态，按槽位索引把道具类型 / 技能 / 数量 / 特殊位等写入 Hero 的槽位数组。
 *
 * <p>承接自 Hero 的六个 setGoodsSlot 重载与两个归一化 helper，逻辑逐句迁移。
 * Hero 通过 lombok 生成的数组访问器暴露槽位数据，本服务以静态方法直接写入，
 * 调用方 SHALL NOT 持有本场 service 实例，更 SHALL NOT 手写 {@code new} 一次性构造。
 */
public class HeroGoodsSlotService implements ProcessService, HeroGoodsSlotAccess {

    /** 英雄贫血化业务能力，由编译期图注入。 */
    private final HeroServiceAccess heroServiceAccess;

    /** Hero pojo 的 dao 具名查询入口，由编译期图注入。 */
    private final ProcessHeroQueryDao processHeroQueryDao;

    /** 由编译期图构造，承接道具槽写入规则。 */
    @Inject
    public HeroGoodsSlotService(ProcessHeroQueryDao processHeroQueryDao, HeroServiceAccess heroServiceAccess) {
        this.heroServiceAccess = heroServiceAccess;

        this.processHeroQueryDao = processHeroQueryDao;
    }

    public void setGoodsSlot(Hero hero, int pos, int skillId, int count) {
        setGoodsSlot(hero, pos, skillId, skillId, count, false, HeroConsts.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL);
    }

    public void setGoodsSlot(Hero hero, int pos, int skillId, int count, boolean ifComposed) {
        setGoodsSlot(hero, pos, skillId, skillId, count, ifComposed, HeroConsts.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL);
    }

    public void setGoodsSlot(Hero hero, int pos, int skillId, int count, boolean ifComposed,
        int specialFlag) {
        setGoodsSlot(hero, pos, skillId, skillId, count, ifComposed, specialFlag);
    }

    public void setGoodsSlot(Hero hero, int pos, int goodsTypeId, int skillId, int count) {
        setGoodsSlot(hero, pos, goodsTypeId, skillId, count, false, HeroConsts.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL);
    }

    public void setGoodsSlot(Hero hero, int pos, int goodsTypeId, int skillId, int count,
        boolean ifComposed) {
        setGoodsSlot(hero, pos, goodsTypeId, skillId, count, ifComposed, HeroConsts.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL);
    }

    /**
     * 写入道具槽：归一化类型 / 技能 / 特殊位 / 数量，必要时清空槽位，并按运行时状态决定是否保留 state。
     *
     * @param hero 目标英雄
     * @param pos 槽位索引
     * @param goodsTypeId 道具类型
     * @param skillId 技能 ID
     * @param count 数量
     * @param ifComposed 是否合成
     * @param specialFlag 特殊位
     */
    public void setGoodsSlot(Hero hero, int pos, int goodsTypeId, int skillId, int count,
        boolean ifComposed, int specialFlag) {
        if (pos < 0 || pos >= processHeroQueryDao.queryGoodsTypeIds(hero).length) {
            return;
        }
        int normalizedGoodsTypeId = Math.max(0, goodsTypeId);
        int normalizedSkillId = Math.max(0, skillId);
        int normalizedSpecialFlag = normalizeGoodsSpecialFlag(specialFlag);
        int normalizedCount = normalizeGoodsCount(count, normalizedSpecialFlag);
        if (normalizedGoodsTypeId <= 0 || normalizedCount <= 0) {
            clearGoodsSlot(hero, pos);
            return;
        }

        boolean keepRuntime = processHeroQueryDao.queryGoodsTypeIds(hero)[pos] == normalizedGoodsTypeId
            && processHeroQueryDao.queryGoodsSkillIds(hero)[pos] == normalizedSkillId
            && heroServiceAccess.hasGoodsAt(hero, pos);
        processHeroQueryDao.queryGoodsTypeIds(hero)[pos] = normalizedGoodsTypeId;
        processHeroQueryDao.queryGoodsSkillIds(hero)[pos] = normalizedSkillId;
        processHeroQueryDao.queryGoodsCounts(hero)[pos] = normalizedCount;
        processHeroQueryDao.queryGoodsSpecialFlags(hero)[pos] = normalizedSpecialFlag;
        if (!keepRuntime) {
            processHeroQueryDao.queryGoodsStates(hero)[pos] = HeroConsts.GOODS_STATE_FREE;
            processHeroQueryDao.queryGoodsStateBeginTimeMillis(hero)[pos] = 0L;
        }
        processHeroQueryDao.queryGoodsComposedFlags(hero)[pos] = ifComposed && heroServiceAccess.hasGoodsAt(hero, pos);
    }

    /** 清空槽位，与 BattleUnitBehaviorService.clearGoodsSlot 逐字等价。 */
    private void clearGoodsSlot(Hero hero, int pos) {
        if (pos < 0 || pos >= processHeroQueryDao.queryGoodsTypeIds(hero).length) {
            return;
        }
        processHeroQueryDao.queryGoodsTypeIds(hero)[pos] = 0;
        processHeroQueryDao.queryGoodsSkillIds(hero)[pos] = 0;
        processHeroQueryDao.queryGoodsCounts(hero)[pos] = 0;
        processHeroQueryDao.queryGoodsSpecialFlags(hero)[pos] = HeroConsts.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL;
        processHeroQueryDao.queryGoodsComposedFlags(hero)[pos] = false;
        processHeroQueryDao.queryGoodsStates(hero)[pos] = HeroConsts.GOODS_STATE_FREE;
        processHeroQueryDao.queryGoodsStateBeginTimeMillis(hero)[pos] = 0L;
    }

    private int normalizeGoodsSpecialFlag(int specialFlag) {
        var switchKey = specialFlag;
        if (switchKey == HeroConsts.GOODS_SPECIFICA_FLAG_INVALID_BUT_NOT_DESTORY
            || switchKey == HeroConsts.GOODS_SPECIFICA_FLAG_INFINITE_USE
            || switchKey == HeroConsts.GOODS_SPECIFICA_FLAG_PENDING) {
            return specialFlag;
        }
        return HeroConsts.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL;
    }

    private int normalizeGoodsCount(int count, int specialFlag) {
        if (specialFlag == HeroConsts.GOODS_SPECIFICA_FLAG_INFINITE_USE
            || specialFlag == HeroConsts.GOODS_SPECIFICA_FLAG_INVALID_BUT_NOT_DESTORY) {
            return Math.max(1, count);
        }
        return Math.max(0, count);
    }
}
