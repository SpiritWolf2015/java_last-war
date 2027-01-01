package com.gzc.just.play.last.war.sceneserver.battle.action;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.system.AbsorbFpChangeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitTableDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.AbsorbFpEntry;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 对齐 C++ ChangeFPInAbsorb：吸附时属性加成 / 解吸时属性回退的定向回归测试。
 *
 * <p>C++ 语义（CSSHero::ChangeFPInAbsorb + ChangeFPData）：
 * 遍历 n32AbsorbAttriChange[i]（固定值）+ n32ConsumePer[i]（百分比千分比），
 * bAdd=TRUE 时加属性，bAdd=FALSE 时减属性。
 */
@DisplayName("ChangeFPInAbsorb 属性加成语义")
class AbsorbFpChangeTest {

    private Hero hero;

    @BeforeEach
    void setUp() {
        hero = new Hero(1001L, 1001L, 1, "hero", "tester", GameObjectCamp.CAMP_1, 1000, 500);
        hero.setPhysicalAttack(100);
        hero.setMagicAttack(80);
        hero.setPhysicalDefense(50);
        hero.setMagicDefense(40);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setLifeSteal(hero, 200);  // 千分比，用于百分比测试
    }

    @Test
    @DisplayName("absorb 后固定值属性应增加，remove 后应恢复原值")
    void absorbFixedValueShouldIncreaseAndRevert() {
        List<AbsorbFpEntry> entries = new ArrayList<>();
        AbsorbFpEntry e1 = new AbsorbFpEntry();
        e1.effectCate = 5;  // PhyAttack
        e1.changeNum = 15;
        e1.percent = 0;
        entries.add(e1);

        AbsorbFpEntry e2 = new AbsorbFpEntry();
        e2.effectCate = 7;  // PhyDefense
        e2.changeNum = 10;
        e2.percent = 0;
        entries.add(e2);

                new AbsorbFpChangeService(new GameUnitWriteDao(new SkillStateAccessImpl()),
                    QuerySupport.unitQuery(),
            new GameUnitTableDao()).applyAbsorbFpChanges(hero, entries, true);
        assertEquals(115, hero.getPhysicalAttack(), "吸附后物攻应 +15");
        assertEquals(60, hero.getPhysicalDefense(), "吸附后物防应 +10");

                new AbsorbFpChangeService(new GameUnitWriteDao(new SkillStateAccessImpl()),
                    QuerySupport.unitQuery(),
            new GameUnitTableDao()).applyAbsorbFpChanges(hero, entries, false);
        assertEquals(100, hero.getPhysicalAttack(), "解吸后物攻应恢复");
        assertEquals(50, hero.getPhysicalDefense(), "解吸后物防应恢复");
    }

    @Test
    @DisplayName("absorb 后百分比属性（如吸血）应增加，remove 后应恢复")
    void absorbPercentValueShouldIncreaseAndRevert() {
        List<AbsorbFpEntry> entries = new ArrayList<>();
        AbsorbFpEntry e = new AbsorbFpEntry();
        e.effectCate = 20;  // PhySuckBlood -> LifeSteal
        e.changeNum = 0;
        e.percent = 50;  // +50‰
        entries.add(e);

                new AbsorbFpChangeService(new GameUnitWriteDao(new SkillStateAccessImpl()),
                    QuerySupport.unitQuery(),
            new GameUnitTableDao()).applyAbsorbFpChanges(hero, entries, true);
        assertEquals(250, QuerySupport.unitQuery().getLifeStealPermilleInt(hero), "吸附后吸血应 +50‰");

                new AbsorbFpChangeService(new GameUnitWriteDao(new SkillStateAccessImpl()),
                    QuerySupport.unitQuery(),
            new GameUnitTableDao()).applyAbsorbFpChanges(hero, entries, false);
        assertEquals(200, QuerySupport.unitQuery().getLifeStealPermilleInt(hero), "解吸后吸血应恢复");
    }

    @Test
    @DisplayName("空条目列表不应修改任何属性")
    void emptyEntriesShouldNotChangeAttributes() {
                new AbsorbFpChangeService(new GameUnitWriteDao(new SkillStateAccessImpl()),
                    QuerySupport.unitQuery(),
            new GameUnitTableDao()).applyAbsorbFpChanges(hero, new ArrayList<>(), true);
        assertEquals(100, hero.getPhysicalAttack());
    }

    @Test
    @DisplayName("null 条目列表不应修改任何属性")
    void nullEntriesShouldNotChangeAttributes() {
                new AbsorbFpChangeService(new GameUnitWriteDao(new SkillStateAccessImpl()),
                    QuerySupport.unitQuery(),
            new GameUnitTableDao()).applyAbsorbFpChanges(hero, null, true);
        assertEquals(100, hero.getPhysicalAttack());
    }

    @Test
    @DisplayName("覆盖吸附槽时应先回退旧属性再加新属性")
    void overwriteSlotShouldRevertOldAndApplyNew() {
        List<AbsorbFpEntry> oldEntries = new ArrayList<>();
        AbsorbFpEntry e1 = new AbsorbFpEntry();
        e1.effectCate = 5;
        e1.changeNum = 20;
        e1.percent = 0;
        oldEntries.add(e1);

        List<AbsorbFpEntry> newEntries = new ArrayList<>();
        AbsorbFpEntry e2 = new AbsorbFpEntry();
        e2.effectCate = 6;  // MagicAttack
        e2.changeNum = 30;
        e2.percent = 0;
        newEntries.add(e2);

        // 模拟吸附旧怪
                new AbsorbFpChangeService(new GameUnitWriteDao(new SkillStateAccessImpl()),
                    QuerySupport.unitQuery(),
            new GameUnitTableDao()).applyAbsorbFpChanges(hero, oldEntries, true);
        assertEquals(120, hero.getPhysicalAttack());

        // 模拟覆盖：先回退旧属性，再加新属性
                new AbsorbFpChangeService(new GameUnitWriteDao(new SkillStateAccessImpl()),
                    QuerySupport.unitQuery(),
            new GameUnitTableDao()).applyAbsorbFpChanges(hero, oldEntries, false);
                new AbsorbFpChangeService(new GameUnitWriteDao(new SkillStateAccessImpl()),
                    QuerySupport.unitQuery(),
            new GameUnitTableDao()).applyAbsorbFpChanges(hero, newEntries, true);
        assertEquals(100, hero.getPhysicalAttack(), "旧物攻加成应被回退");
        assertEquals(110, hero.getMagicAttack(), "新法攻加成应生效");
    }
}
