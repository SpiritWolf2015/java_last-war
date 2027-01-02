package com.gzc.just.play.last.war.sceneserver.skill;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.SkillManager;
import com.gzc.just.play.last.war.sceneserver.process.UnitSkillManagerAccess;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;

/**
 * 技能施放的准入与打断：对齐 C++ CSSAI_Hero::AskUseSkill 与 StopAllSkill
 * （SSAI_Hero.cpp:213-222、248-266）。
 *
 * <p>历史缺陷：Java 曾按「有别的技术在 running 就拒绝」判定（与 C++ 相反），
 * 导致英雄一旦有技能处于 running，所有技能与普攻请求被永久拒绝。</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("技能施放：同名拒绝、其它技能打断、前摇排队")
class SkillCastSwitchTest {

    private static final long NOW = 1_000_000L;

    @Mock
    private GameUnit owner;

    private UnitSkillManagerAccess skillManager;

    private Skill runningSkill;

    private Skill requestedSkill;

    @BeforeEach
    void setUp() {
        when(owner.getCurrentMana()).thenReturn(200);
        when(owner.getCurrentHealth()).thenReturn(1000);
        when(owner.isDead()).thenReturn(false);
        when(owner.getPosX()).thenReturn(0.0);
        when(owner.getPosY()).thenReturn(0.0);
        when(owner.getPosZ()).thenReturn(0.0);
        when(owner.isSilenced()).thenReturn(false);
        when(owner.isBlinded()).thenReturn(false);
        when(owner.isDisarmed()).thenReturn(false);
        when(owner.isStunned()).thenReturn(false);

        skillManager = new SkillManager(owner, null,
            new SkillConfigManager(new CampRelationService(new ProcessGameObjectCampQueryDao()),
                new BattleUnitImpactService(), new SkillTypeService()),
                QuerySupport.skillFactory(),
            new ProcessGameUnitQueryDao(), BattleValueFactoryServices.DAO);
        // 正在运行的技能：非瞬发、前摇 1 秒，保持 running 且状态为 PREPARING
        runningSkill = new Skill(castSwitchConfig(801, "running-skill", false), owner, QuerySupport.access());
        // 本次请求的技能：瞬发，便于断言是否被施放
        requestedSkill = new Skill(castSwitchConfig(802, "requested-skill", true), owner, QuerySupport.access());
        skillManager.learnSkill(runningSkill);
        skillManager.learnSkill(requestedSkill);
    }

    @Test
    @DisplayName("同名技能正在运行时 SHALL 判定为同名、非其它")
    void sameRunningSkillIsDetected() {
        runningSkill.startCast(NOW, null, 0f, 0f, 0f);

        assertTrue(runningSkill.isRunning(), "前一个技能 SHALL 处于 running");
        assertTrue(skillManager.hasSameRunningSkill(801), "同 ID SHALL 命中同名判定");
        assertFalse(skillManager.hasOtherRunningSkill(801), "同 ID SHALL NOT 命中其它判定");
        assertTrue(skillManager.hasOtherRunningSkill(802), "不同 ID SHALL 命中其它判定");
    }

    @Test
    @DisplayName("有其它技能在跑且可打断时 SHALL 打断并施放本次请求的技能")
    void interruptibleOtherSkillIsStoppedAndRequestedSkillStarts() {
        runningSkill.startCast(NOW, null, 0f, 0f, 0f);
        assertTrue(runningSkill.isRunning());

        boolean started = skillManager.startCastSkill(802, null, 0f, 0f, 0f, NOW + 10L);

        assertTrue(started, "有其它技能在跑 SHALL NOT 成为拒绝理由（对齐 C++ StopAllSkill）");
        assertFalse(runningSkill.isRunning(), "被打断的技能 SHALL 立即结束");
        assertTrue(skillManager.getRunningSkill() == null || skillManager.getRunningSkill().getSkillId() == 802,
            "running 技能 SHALL 是被打断后剩余的技能或已结束");
    }

    @Test
    @DisplayName("有其它技能在跑且不可打断时 SHALL 仍尝试施放（对齐 C++ 丢弃 StopAllSkill 返回值）")
    void nonInterruptibleOtherSkillDoesNotBlockCasting() {
        runningSkill.getConfig().setInterruptible(false);
        runningSkill.startCast(NOW, null, 0f, 0f, 0f);
        assertTrue(runningSkill.isRunning());

        boolean started = skillManager.startCastSkill(802, null, 0f, 0f, 0f, NOW + 10L);

        assertTrue(started,
            "施放路径 SHALL NOT 因有技能不可打断而拒绝（SSAI_Hero.cpp:248-266 丢弃 StopAllSkill 返回值）");
        assertTrue(runningSkill.isRunning(), "不可打断的技能 SHALL 继续运行");
    }

    @Test
    @DisplayName("排队技能 SHALL 在当前技能结束后由 heartBeat 施放")
    void queuedSkillIsCastAfterRunningSkillEnds() {
        runningSkill.startCast(NOW, null, 0f, 0f, 0f);
        skillManager.setNextSkill(802, 0L);
        assertTrue(skillManager.getNextSkillId() == 802);

        runningSkill.forceEnd();
        assertFalse(runningSkill.isRunning());

        skillManager.heartBeat(NOW + 20L, 50);

        assertTrue(skillManager.getNextSkillId() == 0, "排队位 SHALL 被消费，SHALL NOT 留下死字段");
    }

    private static SkillConfig castSwitchConfig(int skillId, String name, boolean instant) {
        SkillConfig cfg = new SkillConfig(skillId, name,
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(instant ? SkillType.SINGLE_TARGET : SkillType.SINGLE_TARGET);
        cfg.setSkillLevel(1);
        cfg.setManaCost(0);
        cfg.setCooldownTime(0);
        cfg.setHealthCost(0);
        cfg.setRequiresTarget(false);
        cfg.setInterruptible(true);
        cfg.setInstant(instant);
        cfg.setPrepareDuration(instant ? 0 : 1000);
        cfg.setReleaseDuration(0);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        return cfg;
    }
}
