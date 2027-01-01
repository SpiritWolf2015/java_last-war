package com.gzc.just.play.last.war.sceneserver.gameobject.factory;

import java.util.Objects;
import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryAccess;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 单位运行时工厂：承接 Hero / 小兵 / 野怪 / 召唤物 / 静态建筑 NPC 的创建。
 *
 * <p>对齐 design D4：单位带运行时参数（objGuid、类型、坐标、属性）创建，构造器注入不适用；
 * 由本工厂在装配期注入战斗级依赖 {@link BattleCapabilityBundle}，对外只暴露带运行时参数的创建方法。
 * 调用方 SHALL NOT 再直接 new 单位并把战斗根对象传入。
 *
 * <p>per-battle 实例：每场战斗一份，由 BattleSession 持有，后续阶段迁入 BattleComponent 图。
 */
@BattleScope
public final class BattleUnitFactory implements ProcessService {

    /** 战斗内值对象构造能力，由编译期图注入。 */
    private final BattleValueFactoryAccess battleValueFactoryAccess;

    private final BattleCapabilityBundle battleContext;

    @Inject

    public BattleUnitFactory(BattleCapabilityBundle battleContext, BattleValueFactoryAccess battleValueFactoryAccess) {
        this.battleValueFactoryAccess = battleValueFactoryAccess;

        this.battleContext = Objects.requireNonNull(battleContext, "battleContext");
    }

    /**
     * 创建英雄单位。
     *
     * @param objectId 英雄 objGuid
     * @param userId 所属玩家 guid
     * @param heroTypeId 英雄类型 ID
     * @param heroName 英雄名
     * @param nickname 玩家昵称
     * @param camp 阵营
     * @param maxHealth 最大生命
     * @param maxMana 最大法力
     * @return 已绑定本场战斗上下文的英雄
     */
    public Hero createHero(long objectId, long userId, int heroTypeId, String heroName, String nickname,
        GameObjectCamp camp, int maxHealth, int maxMana) {
        return battleValueFactoryAccess.hero(objectId, userId, heroTypeId, heroName, nickname, camp, maxHealth, maxMana,
            battleContext);
    }

    /**
     * 创建 NPC 单位（小兵 / 野怪 / 祭坛兵 / 引导兵 / 召唤物 / 静态建筑）。
     *
     * @param objectId NPC objGuid
     * @param npcTypeId NPC 类型 ID
     * @param npcName NPC 名
     * @param camp 阵营
     * @param maxHealth 最大生命
     * @param maxMana 最大法力
     * @param attack 攻击
     * @param defense 防御
     * @param speed 速度
     * @return 已绑定本场战斗上下文的 NPC
     */
    public NPC createNpc(long objectId, int npcTypeId, String npcName, GameObjectCamp camp,
        int maxHealth, int maxMana, double attack, double defense, double speed) {
        return new BattleNpc(objectId, npcTypeId, npcName, camp, maxHealth, maxMana, attack, defense, speed,
            battleContext);
    }
}
