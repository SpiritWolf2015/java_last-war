package com.gzc.just.play.last.war.sceneserver.effect;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;


@DisplayName("RangeEffect最小闭环测试")
class RangeEffectTest {

    @AfterEach
    void cleanupPassiveCfg() {
        PassiveSkillConfigManager.getInstance().clearAll();
    }

    private static final class RecordingSession extends BattleSession {

        private final List<Long> triggeredTargets = new CopyOnWriteArrayList<>();
        private final List<Long> triggeredTargetsByStructuredNext = new CopyOnWriteArrayList<>();
        private final List<Integer> triggeredEffectIds = new CopyOnWriteArrayList<>();
        private final List<Integer> rangeModelEmits = new CopyOnWriteArrayList<>();
        private final List<Integer> rangeModelEnds = new CopyOnWriteArrayList<>();


        private RecordingSession(long battleId, String battleName) {
            super(battleId, battleName);
        }

        @Override
        public void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis) {
            if (effectIds != null) {
                triggeredEffectIds.addAll(effectIds);
            }
            if (targets != null) {
                for (GameUnit t : targets) {
                    if (t != null) {
                        triggeredTargets.add(t.getObjectId());
                    }
                }
            }
        }

        @Override
        public void addEffectsFromCfg(List<Integer> effectIds,
                                      GameUnit caster,
                                      List<GameUnit> targets,
                                      long nowMillis,
                                      GameUnit startSkillUnit,
                                      Skill sourceSkill,
                                      Position chainPos,
                                      Vector3 chainDir) {
            addEffectsFromCfg(effectIds, caster, targets, nowMillis);
        }



        @Override
        public void addEffectsFromNextCfgs(List<EffectConfig.NextEffectCfg> nextCfgs,
                                           GameUnit caster,
                                           List<GameUnit> targets,
                                           long nowMillis,
                                           GameUnit startSkillUnit,
                                           Skill sourceSkill,
                                           Position chainPos,
                                           Vector3 chainDir) {
            if (targets != null) {
                for (GameUnit t : targets) {
                    if (t != null) {
                        triggeredTargetsByStructuredNext.add(t.getObjectId());
                    }
                }
            }
        }

        @Override
        public void notifySkillModelRange(long guid, int effectId, int uniqueId,
                                         Vector3 dir,
                                         Position pos) {
            rangeModelEmits.add(uniqueId);
        }


        @Override
        public void notifySkillModelRangeEnd(long guid, int uniqueId) {
            // 兼容老签名：走重载
            notifySkillModelRangeEnd(guid, uniqueId, null);
        }

        @Override
        public void notifySkillModelRangeEnd(long guid, int uniqueId, Position pos) {
            rangeModelEnds.add(uniqueId);
        }
    }

    @Test
    @DisplayName("interval扫描：范围内目标触发intervalNextEffectIds")
    void intervalScanTriggersTargetsInRange() {
        RecordingSession session = new RecordingSession(2L, "range-test");

        GameUnit caster = mock(GameUnit.class);
        when(caster.getObjectId()).thenReturn(20001L);
        when(caster.isHero()).thenReturn(false);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        doNothing().when(caster).initialize();
        when(caster.getPosition()).thenReturn(new Position(0, 0, 0));

        GameUnit inRange = mock(GameUnit.class);
        when(inRange.getObjectId()).thenReturn(20002L);
        when(inRange.isDead()).thenReturn(false);
        when(inRange.getPosition()).thenReturn(new Position(3, 0, 4)); // dist=5

        GameUnit outRange = mock(GameUnit.class);
        when(outRange.getObjectId()).thenReturn(20003L);
        when(outRange.isDead()).thenReturn(false);
        when(outRange.getPosition()).thenReturn(new Position(10, 0, 0));

        when(caster.isEnemy(inRange)).thenReturn(true);
        when(caster.isEnemy(outRange)).thenReturn(true);

        session.registerUnit(caster);
        session.registerUnit(inRange);
        session.registerUnit(outRange);

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(91001);
        cfg.setEffectType(EffectConfig.EffectType.RANGE);
        cfg.setTargetType(EffectConfig.TargetType.ENEMY);
        cfg.setRange(6);
        cfg.setDuration(2000);
        cfg.setIntervalTime(1000);
        cfg.setRangeTimes(2);
        cfg.setIntervalNextEffectIds(List.of(90001));

        RangeEffect range = new RangeEffect(cfg, caster, Collections.emptyList(), 1000);
        session.addEffect(range, 1000);

        // begin 会触发一次 interval
        assertEquals(List.of(20002L), session.triggeredTargets);

        // 下一次 interval（2000）再触发一次
        session.getEffectManager().tick(2000, 1000);
        assertEquals(List.of(20002L, 20002L), session.triggeredTargets);

        session.unregisterUnit(caster.getObjectId(), "end");
        session.unregisterUnit(inRange.getObjectId(), "end");
        session.unregisterUnit(outRange.getObjectId(), "end");
    }

    @Test
    @DisplayName("rangeTimes：限制 interval 触发次数（对齐 C++ n32RangeTimes）")
    void rangeTimesLimitsIntervalTriggers() {
        RecordingSession session = new RecordingSession(3L, "range-times");

        GameUnit caster = mock(GameUnit.class);
        when(caster.getObjectId()).thenReturn(30001L);
        when(caster.isHero()).thenReturn(false);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        doNothing().when(caster).initialize();
        when(caster.getPosition()).thenReturn(new Position(0, 0, 0));

        GameUnit inRange = mock(GameUnit.class);
        when(inRange.getObjectId()).thenReturn(30002L);
        when(inRange.isDead()).thenReturn(false);
        when(inRange.getPosition()).thenReturn(new Position(3, 0, 4)); // dist=5

        when(caster.isEnemy(inRange)).thenReturn(true);

        session.registerUnit(caster);
        session.registerUnit(inRange);

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(91002);
        cfg.setEffectType(EffectConfig.EffectType.RANGE);
        cfg.setTargetType(EffectConfig.TargetType.ENEMY);
        cfg.setRange(6);
        cfg.setDuration(5000);
        cfg.setIntervalTime(1000);
        cfg.setRangeTimes(1);
        cfg.setIntervalNextEffectIds(List.of(90001));

        RangeEffect range = new RangeEffect(cfg, caster, Collections.emptyList(), 1000);
        session.addEffect(range, 1000);

        // begin 触发 1 次
        assertEquals(List.of(30002L), session.triggeredTargets);

        // 再推进多个 interval：由于 rangeTimes=1，不应再触发
        session.getEffectManager().tick(2000, 1000);
        session.getEffectManager().tick(3000, 1000);
        assertEquals(List.of(30002L), session.triggeredTargets);

        session.unregisterUnit(caster.getObjectId(), "end");
        session.unregisterUnit(inRange.getObjectId(), "end");
    }

    @Test
    @DisplayName("bIfHasEffect=false：不下行 RangeEffect/RangeEffectEnd，但仍可触发效果链")
    void rangeHasEffectFalseSkipsDownlinkButKeepsLogic() {
        RecordingSession session = new RecordingSession(4L, "range-has-effect");

        GameUnit caster = mock(GameUnit.class);
        when(caster.getObjectId()).thenReturn(40001L);
        when(caster.isHero()).thenReturn(false);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        doNothing().when(caster).initialize();
        when(caster.getPosition()).thenReturn(new Position(0, 0, 0));

        GameUnit inRange = mock(GameUnit.class);
        when(inRange.getObjectId()).thenReturn(40002L);
        when(inRange.isDead()).thenReturn(false);
        when(inRange.getPosition()).thenReturn(new Position(1, 0, 0));

        when(caster.isEnemy(inRange)).thenReturn(true);

        session.registerUnit(caster);
        session.registerUnit(inRange);

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(91003);
        cfg.setEffectType(EffectConfig.EffectType.RANGE);
        cfg.setTargetType(EffectConfig.TargetType.ENEMY);
        cfg.setRange(6);
        cfg.setDuration(2000);
        cfg.setIntervalTime(1000);
        cfg.setRangeTimes(1);
        cfg.setRangeHasEffect(false);
        cfg.setIntervalNextEffectIds(List.of(90001));

        RangeEffect range = new RangeEffect(cfg, caster, Collections.emptyList(), 1000);
        session.addEffect(range, 1000);

        // 逻辑仍然生效（能触发链）
        assertEquals(List.of(40002L), session.triggeredTargets);

        // 但不应产生表现下行
        assertEquals(List.of(), session.rangeModelEmits);

        // 结束也不应下行
        session.getEffectManager().tick(3000, 2000);
        assertEquals(List.of(), session.rangeModelEnds);

        session.unregisterUnit(caster.getObjectId(), "end");
        session.unregisterUnit(inRange.getObjectId(), "end");
    }

    @Test
    @DisplayName("rangeTimes=0：不触发 interval 命中链（对齐 C++ n32RangeTimes 语义）")
    void rangeTimesZeroShouldNotTrigger() {
        RecordingSession session = new RecordingSession(5L, "range-times-zero");

        GameUnit caster = mock(GameUnit.class);
        when(caster.getObjectId()).thenReturn(50001L);
        when(caster.isHero()).thenReturn(false);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        doNothing().when(caster).initialize();
        when(caster.getPosition()).thenReturn(new Position(0, 0, 0));

        GameUnit inRange = mock(GameUnit.class);
        when(inRange.getObjectId()).thenReturn(50002L);
        when(inRange.isDead()).thenReturn(false);
        when(inRange.getPosition()).thenReturn(new Position(1, 0, 0));
        when(caster.isEnemy(inRange)).thenReturn(true);

        session.registerUnit(caster);
        session.registerUnit(inRange);

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(91004);
        cfg.setEffectType(EffectConfig.EffectType.RANGE);
        cfg.setTargetType(EffectConfig.TargetType.ENEMY);
        cfg.setRange(6);
        cfg.setDuration(2000);
        cfg.setIntervalTime(500);
        cfg.setRangeTimes(0);
        cfg.setIntervalNextEffectIds(List.of(90001));

        RangeEffect range = new RangeEffect(cfg, caster, Collections.emptyList(), 1000);
        session.addEffect(range, 1000);

        session.getEffectManager().tick(1500, 500);
        session.getEffectManager().tick(2000, 500);

        assertEquals(List.of(), session.triggeredTargets);

        session.unregisterUnit(caster.getObjectId(), "end");
        session.unregisterUnit(inRange.getObjectId(), "end");
    }

    @Test
    @DisplayName("intervalNextEffects：优先走结构化链路（addEffectsFromNextCfgs）")
    void intervalStructuredNextShouldBePreferred() {
        RecordingSession session = new RecordingSession(6L, "range-structured-next");

        GameUnit caster = mock(GameUnit.class);
        when(caster.getObjectId()).thenReturn(60001L);
        when(caster.isHero()).thenReturn(false);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        doNothing().when(caster).initialize();
        when(caster.getPosition()).thenReturn(new Position(0, 0, 0));

        GameUnit inRange = mock(GameUnit.class);
        when(inRange.getObjectId()).thenReturn(60002L);
        when(inRange.isDead()).thenReturn(false);
        when(inRange.getPosition()).thenReturn(new Position(1, 0, 0));
        when(caster.isEnemy(inRange)).thenReturn(true);

        session.registerUnit(caster);
        session.registerUnit(inRange);

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(91005);
        cfg.setEffectType(EffectConfig.EffectType.RANGE);
        cfg.setTargetType(EffectConfig.TargetType.ENEMY);
        cfg.setRange(6);
        cfg.setDuration(2000);
        cfg.setIntervalTime(500);
        cfg.setRangeTimes(1);
        cfg.setIntervalNextEffects(List.of(new EffectConfig.NextEffectCfg(90001, 0, List.of())));
        cfg.setIntervalNextEffectIds(List.of(90002));

        RangeEffect range = new RangeEffect(cfg, caster, Collections.emptyList(), 1000);
        session.addEffect(range, 1000);

        assertEquals(List.of(60002L), session.triggeredTargetsByStructuredNext);
        assertEquals(List.of(), session.triggeredTargets);

        session.unregisterUnit(caster.getObjectId(), "end");
        session.unregisterUnit(inRange.getObjectId(), "end");
    }

    @Test
    @DisplayName("无intervalNext链时仍应触发命中被动（对齐C++ OnSkillHitTarget）")
    void noIntervalNextShouldStillTriggerHitPassive() {
        RecordingSession session = new RecordingSession(7L, "range-passive-only");

        GameUnit caster = mock(GameUnit.class);
        when(caster.getObjectId()).thenReturn(70001L);
        when(caster.isHero()).thenReturn(false);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        doNothing().when(caster).initialize();
        when(caster.getPosition()).thenReturn(new Position(0, 0, 0));

        GameUnit inRange = mock(GameUnit.class);
        when(inRange.getObjectId()).thenReturn(70002L);
        when(inRange.isDead()).thenReturn(false);
        when(inRange.getPosition()).thenReturn(new Position(1, 0, 0));
        when(caster.isEnemy(inRange)).thenReturn(true);

        session.registerUnit(caster);
        session.registerUnit(inRange);

        PassiveSkillConfig passive = new PassiveSkillConfig();
        passive.setPassiveSkillId(97001);
        passive.addTriggerType(PassiveSkillTriggerType.SKILL_ATTACK);
        passive.setTriggerRatePermille(1000);
        passive.setTargetType(PassiveSkillConfig.PassiveSkillTargetType.SELF);
        passive.setTriggerNextEffectIds(List.of(99001));

        PassiveSkillConfigManager.getInstance().register(passive);
        session.getPassiveSkillManager().addPassiveSkill(caster, 97001, 1000);

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(91006);
        cfg.setEffectType(EffectConfig.EffectType.RANGE);
        cfg.setTargetType(EffectConfig.TargetType.ENEMY);
        cfg.setRange(6);
        cfg.setDuration(2000);
        cfg.setIntervalTime(500);
        cfg.setRangeTimes(1);

        RangeEffect range = new RangeEffect(cfg, caster, Collections.emptyList(), 1000);
        session.addEffect(range, 1000);

        assertTrue(session.triggeredEffectIds.contains(99001));

        session.unregisterUnit(caster.getObjectId(), "end");
        session.unregisterUnit(inRange.getObjectId(), "end");
    }

    @Test
    @DisplayName("扇形：目标与AOE中心重合时直接命中（对齐 C++ checkPos.Equal(m_CurPos)）")
    void sectorCenterOverlapShouldHit() {
        RecordingSession session = new RecordingSession(8L, "sector-center-overlap");

        GameUnit caster = mock(GameUnit.class);
        when(caster.getObjectId()).thenReturn(80001L);
        when(caster.isHero()).thenReturn(false);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        doNothing().when(caster).initialize();
        when(caster.getPosition()).thenReturn(new Position(5, 0, 5));
        when(caster.getDirection()).thenReturn(new Vector3(1, 0, 0));

        // 目标恰好站在 AOE 中心（与施法者位置重合）
        GameUnit targetAtCenter = mock(GameUnit.class);
        when(targetAtCenter.getObjectId()).thenReturn(80002L);
        when(targetAtCenter.isDead()).thenReturn(false);
        when(targetAtCenter.getPosition()).thenReturn(new Position(5, 0, 5));
        when(caster.isEnemy(targetAtCenter)).thenReturn(true);

        session.registerUnit(caster);
        session.registerUnit(targetAtCenter);

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(91010);
        cfg.setEffectType(EffectConfig.EffectType.RANGE);
        cfg.setTargetType(EffectConfig.TargetType.ENEMY);
        cfg.setRangeShapeType(EffectConfig.RangeShapeType.SECTOR);
        cfg.setRangePar1(10.0f);  // 半径
        cfg.setRangePar2(1.0f);   // 弧度（约57度）
        cfg.setDuration(2000);
        cfg.setIntervalTime(1000);
        cfg.setRangeTimes(1);
        cfg.setIntervalNextEffectIds(List.of(90001));

        RangeEffect range = new RangeEffect(cfg, caster, Collections.emptyList(), 1000);
        session.addEffect(range, 1000);

        // 目标在中心应直接命中
        assertEquals(List.of(80002L), session.triggeredTargets,
                "Target at AOE center should be hit in SECTOR shape (C++ center-overlap special case)");

        session.unregisterUnit(caster.getObjectId(), "end");
        session.unregisterUnit(targetAtCenter.getObjectId(), "end");
    }

    @Test
    @DisplayName("releaseTimeDelay：Begin后延迟期内不触发命中扫描（对齐 C++ n32ReleaseTimeDelay）")
    void releaseTimeDelayShouldSuppressEarlyScans() {
        RecordingSession session = new RecordingSession(9L, "release-time-delay");

        GameUnit caster = mock(GameUnit.class);
        when(caster.getObjectId()).thenReturn(90001L);
        when(caster.isHero()).thenReturn(false);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        doNothing().when(caster).initialize();
        when(caster.getPosition()).thenReturn(new Position(0, 0, 0));

        GameUnit inRange = mock(GameUnit.class);
        when(inRange.getObjectId()).thenReturn(90002L);
        when(inRange.isDead()).thenReturn(false);
        when(inRange.getPosition()).thenReturn(new Position(1, 0, 0));
        when(caster.isEnemy(inRange)).thenReturn(true);

        session.registerUnit(caster);
        session.registerUnit(inRange);

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(91011);
        cfg.setEffectType(EffectConfig.EffectType.RANGE);
        cfg.setTargetType(EffectConfig.TargetType.ENEMY);
        cfg.setRange(6);
        cfg.setDuration(5000);
        cfg.setIntervalTime(500);
        cfg.setRangeTimes(3);
        cfg.setReleaseTimeDelay(2000);  // 2秒前摇
        cfg.setIntervalNextEffectIds(List.of(90001));

        long t0 = 1000;
        RangeEffect range = new RangeEffect(cfg, caster, Collections.emptyList(), t0);
        session.addEffect(range, t0);

        // begin 触发一次（begin 内的 tryTriggerInterval 不受 releaseTimeDelay 影响，
        // 但 C++ 的 Begin 末尾也是调 Update，而 Update 中 releaseTimeDelay 检查在前。
        // Java 的 onBegin 直接调 tryTriggerInterval 跳过了 onUpdate 的 delay check，
        // 所以 begin 仍会触发一次 interval。这里验证 onUpdate 层面的延迟。
        int beginHits = session.triggeredTargets.size();

        // t0+500=1500：在 releaseTimeDelay(2000) 范围内，不应触发
        session.getEffectManager().tick(t0 + 500, 500);
        assertEquals(beginHits, session.triggeredTargets.size(),
                "Should NOT trigger interval during releaseTimeDelay period (500ms into delay)");

        // t0+1500=2500：仍在 releaseTimeDelay(2000) 范围内
        session.getEffectManager().tick(t0 + 1500, 1000);
        assertEquals(beginHits, session.triggeredTargets.size(),
                "Should NOT trigger interval during releaseTimeDelay period (1500ms into delay)");

        // t0+2500=3500：已过 releaseTimeDelay(2000)，应恢复正常触发
        session.getEffectManager().tick(t0 + 2500, 1000);
        assertTrue(session.triggeredTargets.size() > beginHits,
                "Should trigger interval AFTER releaseTimeDelay period expires");

        session.unregisterUnit(caster.getObjectId(), "end");
        session.unregisterUnit(inRange.getObjectId(), "end");
    }

    @Test
    @DisplayName("次数用完后仍保持lifeTime存活（对齐 C++ m_RangeTimes >= n32RangeTimes 但 lifeTime 未到）")
    void rangeTimesExhaustedStillAliveDuringLifeTime() {
        RecordingSession session = new RecordingSession(10L, "times-exhausted-alive");

        GameUnit caster = mock(GameUnit.class);
        when(caster.getObjectId()).thenReturn(100001L);
        when(caster.isHero()).thenReturn(false);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        doNothing().when(caster).initialize();
        when(caster.getPosition()).thenReturn(new Position(0, 0, 0));

        GameUnit inRange = mock(GameUnit.class);
        when(inRange.getObjectId()).thenReturn(100002L);
        when(inRange.isDead()).thenReturn(false);
        when(inRange.getPosition()).thenReturn(new Position(1, 0, 0));
        when(caster.isEnemy(inRange)).thenReturn(true);

        session.registerUnit(caster);
        session.registerUnit(inRange);

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(91012);
        cfg.setEffectType(EffectConfig.EffectType.RANGE);
        cfg.setTargetType(EffectConfig.TargetType.ENEMY);
        cfg.setRange(6);
        cfg.setDuration(5000);    // lifeTime=5秒
        cfg.setIntervalTime(500);
        cfg.setRangeTimes(1);     // 只触发1次
        cfg.setRangeHasEffect(true);
        cfg.setIntervalNextEffectIds(List.of(90001));

        long t0 = 1000;
        RangeEffect range = new RangeEffect(cfg, caster, Collections.emptyList(), t0);
        session.addEffect(range, t0);

        // begin 触发 1 次（次数用完）
        assertEquals(List.of(100002L), session.triggeredTargets);

        // t0+1000=2000：次数已用完，但 lifeTime 未到，Range 不应结束（仍作为视野对象存活）
        session.getEffectManager().tick(t0 + 1000, 1000);
        assertTrue(range.isActive(), "Range should still be active when times exhausted but lifeTime not expired");
        // 不应再触发更多命中
        assertEquals(List.of(100002L), session.triggeredTargets,
                "No more interval triggers after rangeTimes exhausted");

        // t0+3000=4000：lifeTime 仍未到（5000ms），Range 应继续存活
        session.getEffectManager().tick(t0 + 3000, 2000);
        assertTrue(range.isActive(), "Range should still be alive at 3000ms (lifeTime=5000ms)");

        // t0+5001=6001：lifeTime 已过（>5000ms），Range 应结束
        session.getEffectManager().tick(t0 + 5001, 2001);
        assertTrue(!range.isActive(), "Range should end after lifeTime expired");

        // 有视野表现时，结束应下行 RangeEffectEnd
        assertTrue(session.rangeModelEnds.size() > 0,
                "Should emit RangeEffectEnd when rangeHasEffect=true and lifeTime expires");

        session.unregisterUnit(caster.getObjectId(), "end");
        session.unregisterUnit(inRange.getObjectId(), "end");
    }
}


