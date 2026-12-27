package com.gzc.just.play.last.war.sceneserver.battle.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSystemConsts;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroService;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.process.BattleUnitCombatService;
import com.gzc.just.play.last.war.sceneserver.process.UnitCapabilityProvider;

/** 泉水范围生命/法力恢复：对齐 C++ CSSGameUnit::CheckRecover 的 20%/秒加成门禁。 */
@DisplayName("泉水范围生命法力恢复验收")
class BattleSpringRecoveryTest {

    private BattleUnitCombatService service;

    private Hero hero;

    private long now;

    @BeforeEach
    void setUp() {
        service = new BattleUnitCombatService(new UnitCapabilityProvider());
        now = System.currentTimeMillis();
        hero = new Hero(1001L, 1L, 10001, "HeroA", "P1", GameObjectCamp.CAMP_1, 1000, 500);
        new HeroService().setBornPos(hero, 0, 0, 0, 0);
        hero.setPosX(0);
        hero.setPosZ(0);
        hero.setCurrentHealth(400);
        hero.setCurrentMana(100);
    }

    @Test
    @DisplayName("springRecoversHp：泉水内每秒补 20% MaxHP + 基础速率，且绕过受伤延迟")
    void springShouldRecoverTwentyPercentMaxHp() {
        // 构造时 lastDamageTakenTimeMillis=now、healthRecoverDelay=5000，正处延迟窗口内
        service.recoverHealth(hero, now, 1000);

        assertEquals(601, hero.getCurrentHealth(),
            "泉水内 SHALL 追加 MaxHP*0.20=200，加基础 1 点/秒，且不受 healthRecoverDelay 拦截");
    }

    @Test
    @DisplayName("springRecoversMp：泉水内每秒补 20% MaxMP + 基础速率，且绕过消耗延迟")
    void springShouldRecoverTwentyPercentMaxMp() {
        service.recoverMana(hero, now, 1000);

        assertEquals(201, hero.getCurrentMana(),
            "泉水内 SHALL 追加 MaxMP*0.20=100，加基础 1 点/秒，且不受 manaRecoverDelay 拦截");
    }

    @Test
    @DisplayName("outsideSpring：泉水外保持既有 delay 门禁与 1 点/秒基础速率")
    void outsideSpringShouldKeepBaseRateAndDelay() {
        hero.setPosX(600);

        service.recoverHealth(hero, now, 1000);
        assertEquals(400, hero.getCurrentHealth(), "泉水外 SHALL 受 healthRecoverDelay 拦截");

        service.recoverHealth(hero, now + 6000, 1000);
        assertEquals(401, hero.getCurrentHealth(), "泉水外超出 delay 后 SHALL 只恢复基础 1 点");
    }

    @Test
    @DisplayName("bornPosNotInitialized：出生点未初始化不触发泉水加成")
    void bornPosNotInitializedShouldNotTriggerSpring() {
        hero.setBornPosInitialized(false);

        service.recoverHealth(hero, now, 1000);

        assertEquals(400, hero.getCurrentHealth(),
            "bornPosInitialized=false SHALL 视为无泉水，仍受 healthRecoverDelay 拦截");
    }

    @Test
    @DisplayName("nonHeroUnit：非英雄单位不触发泉水加成")
    void nonHeroShouldNotGetSpringBonus() {
        GameUnit unit = mock(GameUnit.class);
        when(unit.getCurrentHealth()).thenReturn(400);
        when(unit.getMaxHealth()).thenReturn(1000);
        when(unit.getHealthRecoverRate()).thenReturn(1.0);
        when(unit.getHealthRecoverDelay()).thenReturn(0L);
        when(unit.getHealthRecoverAccumulator()).thenReturn(0.0);
        when(unit.isAlive()).thenReturn(true);
        when(unit.isDead()).thenReturn(false);
        when(unit.getListeners()).thenReturn(List.of());

        service.recoverHealth(unit, now, 1000);

        verify(unit).setCurrentHealth(401);
    }

    @Test
    @DisplayName("constantsAndWiring：常量落 Consts 类、泉水判定与速率接线源码锁")
    void constantsAndWiringShouldBeLocked() throws IOException {
        assertEquals(500.0, BattleSystemConsts.SPRING_RECOVER_RADIUS);
        assertEquals(0.20, BattleSystemConsts.SPRING_RECOVER_RATIO);
        String source = read("scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/"
            + "process/BattleUnitCombatService.java");
        assertTrue(source.contains("private boolean isHeroInSpring(GameUnit unit)"),
            "SHALL 有泉水判定，含 instanceof Hero 与 bornPosInitialized");
        assertTrue(source.contains("instanceof Hero hero"), "泉水判定 SHALL 只认英雄");
        assertTrue(source.contains("dx * dx + dz * dz < radius * radius"),
            "SHALL 对齐 C++ Vector3D.h:49-55 的 XZ 平面平方距离严格小于");
        assertTrue(source.contains(
            "recoverRate += ProcessGameUnitQueryDao.getMaxHealth(unit) * BattleSystemConsts.SPRING_RECOVER_RATIO"));
        assertTrue(source.contains(
            "recoverRate += ProcessGameUnitQueryDao.getMaxMana(unit) * BattleSystemConsts.SPRING_RECOVER_RATIO"));
        assertTrue(source.contains("if (!inSpring && ProcessGameUnitQueryDao.getHealthRecoverDelay(unit) > 0"),
            "泉水内 SHALL 绕过 healthRecoverDelay");
        assertTrue(source.contains("if (!inSpring && ProcessGameUnitQueryDao.getManaRecoverDelay(unit) > 0"),
            "泉水内 SHALL 绕过 manaRecoverDelay");
        String consts = read("scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/"
            + "battle/system/BattleSystemConsts.java");
        assertTrue(consts.contains("SPRING_RECOVER_RADIUS = 500.0"));
        assertTrue(consts.contains("SPRING_RECOVER_RATIO = 0.20"));
    }

    private static String read(String relative) throws IOException {
        return Files.readString(repoRoot().resolve(relative), StandardCharsets.UTF_8);
    }

    private static Path repoRoot() {
        Path current = Paths.get("").toAbsolutePath();
        for (int i = 0; i < 4 && current != null; i++) {
            if (Files.isRegularFile(current.resolve("common/pom.xml"))
                && Files.isRegularFile(current.resolve("scene-server/pom.xml"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate repo root");
    }
}
