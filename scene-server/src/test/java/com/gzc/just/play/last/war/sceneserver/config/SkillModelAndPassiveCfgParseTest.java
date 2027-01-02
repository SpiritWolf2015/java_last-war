package com.gzc.just.play.last.war.sceneserver.config;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.google.protobuf.ByteString;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.compat.ReflectionTestUtils;
import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec;
import com.gzc.just.play.last.war.common.config.cs.SPassiveEffectCfg;
import com.gzc.just.play.last.war.common.config.cs.SPassiveSkillCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelAccountCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelBaseCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelBufCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelEmitCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelLeadingCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelLinkCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelMoveCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelPurificationCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelRangeCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelSwitchCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModuleSummonCfg;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveSkillTriggerTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveConfigServices;
import com.gzc.just.play.last.war.sceneserver.process.PassiveSkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.PassiveSkillConfigStoreImpl;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPassiveEffectConfigQueryDao;

/**
 * 10 个 SkillModel 表与被动配置的解析回归测试。
 *
 * payload 由 CS 侧用 {@link ConfigPayloadCodec} 编码，SS 侧解码后读取共享 POJO 字段；
 * 这里构造 POJO 时沿用改造前 struct 用例里的取值，期望值与改造前保持一致。
 */
@DisplayName("SkillModel 与被动：msgpack 共享 POJO 解析")
class SkillModelAndPassiveCfgParseTest {

    private static final ConfigPayloadCodec CODEC = new ConfigPayloadCodec();

    /** 沿用改造前 newCfg() 的基类取值：modelId + eSkillModelType=1 + bIsCoolDown + n32TriggerRate=500 等。 */
    private static <T extends SSkillModelBaseCfg> T newCfg(T cfg, int modelId) {
        cfg.skillModelID = modelId;
        cfg.skillModelType = 1;
        cfg.isCoolDown = true;
        cfg.triggerRate = 500;
        cfg.ifAffectBuilding = false;
        cfg.ifAffectHero = true;
        cfg.ifAffectMonster = true;
        cfg.targetType = 1;
        cfg.buffTarget = 2;
        cfg.releaseTimeDelay = 120;
        cfg.skillModelList[0].skillEffectID = 99001;
        cfg.skillModelList[0].delay = 250;
        return cfg;
    }

    private static ByteString payload(Object cfg) {
        return ByteString.copyFrom(CODEC.encode(cfg));
    }

    private static CSToSS.NotifySkillModelAccountCfgCfgList accountMsg(int id) {
        SSkillModelAccountCfg src = newCfg(new SSkillModelAccountCfg(), id);
        src.effectInfo.effectCate = 1;
        src.effectInfo.effectBaseValue = 100;
        return CSToSS.NotifySkillModelAccountCfgCfgList.newBuilder()
            .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelAccountCfgCfgList)
            .addCfgBytes(payload(src))
            .build();
    }

    @Test
    @DisplayName("10 个 SkillModel 表 SHALL 都能解析并注册")
    void loadsAllSkillModelTables() {
        SkillConfigManager manager = new com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager();
        ReflectionTestUtils.setField(manager, "codec", CODEC);

        manager.loadSkillModelAccountCfgList(accountMsg(61001));
        manager.loadSkillModelEmitCfgList(msg(CSToSS.NotifySkillModelEmitCfgList.newBuilder()
            .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelEmitCfgList),
            newCfg(new SSkillModelEmitCfg(), 61002)));
        manager.loadSkillModelRangeCfgList(msg(CSToSS.NotifySkillModelRangeCfgList.newBuilder()
            .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelRangeCfgList),
            newCfg(new SSkillModelRangeCfg(), 61003)));
        manager.loadSkillModelLeadingCfgList(msg(CSToSS.NotifySkillModelLeadingCfgList.newBuilder()
            .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelLeadingCfgList),
            newCfg(new SSkillModelLeadingCfg(), 61004)));
        manager.loadSkillModelBufCfgList(msg(CSToSS.NotifySkillModelBufCfgList.newBuilder()
            .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelBufCfgList),
            newCfg(new SSkillModelBufCfg(), 61005)));
        manager.loadSkillModelSummonCfgList(msg(CSToSS.NotifySkillModelSummonCfgList.newBuilder()
            .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelSummonCfgList),
            newCfg(new SSkillModuleSummonCfg(), 61006)));
        manager.loadSkillModelMoveCfgList(msg(CSToSS.NotifySkillModelMoveCfgList.newBuilder()
            .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelMoveCfgList),
            newCfg(new SSkillModelMoveCfg(), 61007)));
        manager.loadSkillModelSwitchCfgList(msg(CSToSS.NotifySkillModelSwitchCfgList.newBuilder()
            .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelSwitchCfgList),
            newCfg(new SSkillModelSwitchCfg(), 61008)));
        manager.loadSkillModelPurificationCfgList(msg(CSToSS.NotifySkillModelPurificationCfgList.newBuilder()
            .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelPurificationCfgList),
            newCfg(new SSkillModelPurificationCfg(), 61009)));
        manager.loadSkillModelLinkCfgList(msg(CSToSS.NotifySkillModelLinkCfgList.newBuilder()
            .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelLinkCfgList),
            newCfg(new SSkillModelLinkCfg(), 61010)));

        for (int id = 61001; id <= 61010; id++) {
            assertNotNull(manager.getEffectConfig(id), "技能模型 " + id + " 应被注册");
        }
    }

    @Test
    @DisplayName("被动技能与三种被动效果 SHALL 都能解析")
    void loadsPassiveTables() {
        PassiveSkillConfigManager passive =
            new PassiveSkillConfigManager(new ProcessPassiveEffectConfigQueryDao(),
                new PassiveSkillTriggerTypeService(), PassiveConfigServices.EFFECT, PassiveConfigServices.SKILL,
                    BattleValueFactoryServices.DAO, new PassiveSkillConfigStoreImpl());
        ReflectionTestUtils.setField(passive, "codec", CODEC);

        SPassiveSkillCfg skill = new SPassiveSkillCfg();
        skill.passiveSkillID = 81001;
        skill.releaseWay = 1;
        skill.upgradeLevel = 2;
        skill.cooldown = 1500;
        skill.triggerType[0] = 7;
        skill.triggerRate = 600;
        skill.triggerInterval = 0;
        skill.ifAffectBuilding = false;
        skill.ifAffectHero = true;
        skill.ifAffectMonster = true;
        skill.passiveSkillTargetType = 2;
        skill.ifEffectOnDis = false;
        skill.startSkillModelList[0].skillEffectID = 99001;
        passive.loadPassitiveSkillCfgList(CSToSS.NotifyPassitiveSkillCfgList.newBuilder()
            .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyPassitiveSkillCfgList)
            .addCfgBytes(payload(skill))
            .build());

        passive.loadPassitiveEffectBloodSeekCfgList(effectMsg(
            CSToSS.NotifyPassitiveEffectBloodSeekCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyPassitiveEffectBloodSeekCfgList),
            82001, 50, 300));
        passive.loadPassitiveEffectReboundCfgList(effectMsg(
            CSToSS.NotifyPassitiveEffectReboundCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyPassitiveEffectReboundCfgList),
            82002, 60, 200));
        passive.loadPassitiveEffectReliveCfgList(effectMsg(
            CSToSS.NotifyPassitiveEffectReliveCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyPassitiveEffectReliveCfgList),
            82003, 5000, 100));

        assertNotNull(passive.getConfig(81001), "被动技能 81001 应被注册");
        assertNotNull(passive.getPassiveEffectConfig(82001), "bloodseek 效果应被注册");
        assertNotNull(passive.getPassiveEffectConfig(82002), "rebound 效果应被注册");
        assertNotNull(passive.getPassiveEffectConfig(82003), "relive 效果应被注册");
    }

    /** bloodseek / rebound：POJO 共用前 5 个字段，后两个取值分别是 baseValue 与 percent。 */
    private static SPassiveEffectCfg harmEffect(int id, int baseValue, int percent) {
        SPassiveEffectCfg src = new SPassiveEffectCfg();
        src.passitiveEffectID = id;
        src.baseValue = baseValue;
        src.percent = percent;
        return src;
    }

    /** relive：沿用改造前用例的 n32WaitMilSec=5000 / n32BaseHP=100。 */
    private static SPassiveEffectCfg reliveEffect(int id, int waitMilSec, int baseHp) {
        SPassiveEffectCfg src = new SPassiveEffectCfg();
        src.passitiveEffectID = id;
        src.waitMilSec = waitMilSec;
        src.baseHP = baseHp;
        return src;
    }

    private static CSToSS.NotifySkillModelEmitCfgList msg(CSToSS.NotifySkillModelEmitCfgList.Builder b,
        SSkillModelEmitCfg cfg) {
        return b.addCfgBytes(payload(cfg)).build();
    }

    private static CSToSS.NotifySkillModelRangeCfgList msg(CSToSS.NotifySkillModelRangeCfgList.Builder b,
        SSkillModelRangeCfg cfg) {
        return b.addCfgBytes(payload(cfg)).build();
    }

    private static CSToSS.NotifySkillModelLeadingCfgList msg(CSToSS.NotifySkillModelLeadingCfgList.Builder b,
        SSkillModelLeadingCfg cfg) {
        return b.addCfgBytes(payload(cfg)).build();
    }

    private static CSToSS.NotifySkillModelBufCfgList msg(CSToSS.NotifySkillModelBufCfgList.Builder b,
        SSkillModelBufCfg cfg) {
        return b.addCfgBytes(payload(cfg)).build();
    }

    private static CSToSS.NotifySkillModelSummonCfgList msg(CSToSS.NotifySkillModelSummonCfgList.Builder b,
        SSkillModuleSummonCfg cfg) {
        return b.addCfgBytes(payload(cfg)).build();
    }

    private static CSToSS.NotifySkillModelMoveCfgList msg(CSToSS.NotifySkillModelMoveCfgList.Builder b,
        SSkillModelMoveCfg cfg) {
        return b.addCfgBytes(payload(cfg)).build();
    }

    private static CSToSS.NotifySkillModelSwitchCfgList msg(CSToSS.NotifySkillModelSwitchCfgList.Builder b,
        SSkillModelSwitchCfg cfg) {
        return b.addCfgBytes(payload(cfg)).build();
    }

    private static CSToSS.NotifySkillModelPurificationCfgList msg(CSToSS.NotifySkillModelPurificationCfgList.Builder b,
        SSkillModelPurificationCfg cfg) {
        return b.addCfgBytes(payload(cfg)).build();
    }

    private static CSToSS.NotifySkillModelLinkCfgList msg(CSToSS.NotifySkillModelLinkCfgList.Builder b,
        SSkillModelLinkCfg cfg) {
        return b.addCfgBytes(payload(cfg)).build();
    }

    private static CSToSS.NotifyPassitiveEffectBloodSeekCfgList effectMsg(
        CSToSS.NotifyPassitiveEffectBloodSeekCfgList.Builder b, int id, int baseValue, int percent) {
        return b.addCfgBytes(payload(harmEffect(id, baseValue, percent))).build();
    }

    private static CSToSS.NotifyPassitiveEffectReboundCfgList effectMsg(
        CSToSS.NotifyPassitiveEffectReboundCfgList.Builder b, int id, int baseValue, int percent) {
        return b.addCfgBytes(payload(harmEffect(id, baseValue, percent))).build();
    }

    private static CSToSS.NotifyPassitiveEffectReliveCfgList effectMsg(
        CSToSS.NotifyPassitiveEffectReliveCfgList.Builder b, int id, int waitMilSec, int baseHp) {
        return b.addCfgBytes(payload(reliveEffect(id, waitMilSec, baseHp))).build();
    }
}
