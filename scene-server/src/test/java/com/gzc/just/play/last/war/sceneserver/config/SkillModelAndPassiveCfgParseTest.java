package com.gzc.just.play.last.war.sceneserver.config;

import com.google.protobuf.ByteString;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 10 个 SkillModel 表与被动配置的 bytes 解析回归测试。
 *
 * 布局与 CsSkillCfgCodecs 编码端一致：基类前缀 1188（效果链起点 36），
 * 派生字段自 1188 起；被动技能 3832 字节，三种效果 20/20/24 字节。
 */
@DisplayName("SkillModel 与被动：二进制 struct 解析")
class SkillModelAndPassiveCfgParseTest {

    private static final int BASE_LEN = 1188;

    private static ByteBuffer newCfg(int size, int modelId) {
        ByteBuffer buf = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(0, modelId);
        buf.putInt(4, 1);          // eSkillModelType
        buf.put(8, (byte) 1);      // bIsCoolDown
        buf.putInt(12, 500);       // n32TriggerRate
        buf.put(16, (byte) 0);     // bIfAffectBuilding
        buf.put(17, (byte) 1);     // bIfAffectHero
        buf.put(18, (byte) 1);     // bIfAffectMonster
        buf.putInt(24, 1);         // eTargetType
        buf.putInt(28, 2);         // eBuffTarget
        buf.putInt(32, 120);       // n32ReleaseTimeDelay
        buf.putInt(36, 99001);     // asSkillModelList[0].id
        buf.putInt(40, 250);       // delay
        return buf;
    }

    private static CSToSS.NotifySkillModelAccountCfgCfgList accountMsg(int id) {
        ByteBuffer buf = newCfg(1472, id);
        buf.putInt(BASE_LEN, 1);                 // sEffectInfo.eEffectCate
        buf.putInt(BASE_LEN + 4, 100);           // n32EffectBaseValue
        return CSToSS.NotifySkillModelAccountCfgCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelAccountCfgCfgList)
                .addCfgBytes(ByteString.copyFrom(buf.array()))
                .build();
    }

    @Test
    @DisplayName("10 个 SkillModel 表 SHALL 都能解析并注册")
    void loadsAllSkillModelTables() {
        SkillConfigManager manager = new com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager();

        manager.loadSkillModelAccountCfgList(accountMsg(61001));
        manager.loadSkillModelEmitCfgList(msg(CSToSS.NotifySkillModelEmitCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelEmitCfgList), newCfg(1240, 61002)));
        manager.loadSkillModelRangeCfgList(msg(CSToSS.NotifySkillModelRangeCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelRangeCfgList), newCfg(1272, 61003)));
        manager.loadSkillModelLeadingCfgList(msg(CSToSS.NotifySkillModelLeadingCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelLeadingCfgList), newCfg(1196, 61004)));
        manager.loadSkillModelBufCfgList(msg(CSToSS.NotifySkillModelBufCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelBufCfgList), newCfg(4976, 61005)));
        manager.loadSkillModelSummonCfgList(msg(CSToSS.NotifySkillModelSummonCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelSummonCfgList), newCfg(1256, 61006)));
        manager.loadSkillModelMoveCfgList(msg(CSToSS.NotifySkillModelMoveCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelMoveCfgList), newCfg(1224, 61007)));
        manager.loadSkillModelSwitchCfgList(msg(CSToSS.NotifySkillModelSwitchCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelSwitchCfgList), newCfg(1264, 61008)));
        manager.loadSkillModelPurificationCfgList(msg(CSToSS.NotifySkillModelPurificationCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelPurificationCfgList), newCfg(1272, 61009)));
        manager.loadSkillModelLinkCfgList(msg(CSToSS.NotifySkillModelLinkCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelLinkCfgList), newCfg(3524, 61010)));

        for (int id = 61001; id <= 61010; id++) {
            assertNotNull(manager.getEffectConfig(id), "技能模型 " + id + " 应被注册");
        }
    }

    @Test
    @DisplayName("被动技能与三种被动效果 SHALL 都能解析")
    void loadsPassiveTables() {
        PassiveSkillConfigManager passive = new PassiveSkillConfigManager();

        ByteBuffer skill = ByteBuffer.allocate(3832).order(ByteOrder.LITTLE_ENDIAN);
        skill.putInt(0, 81001);
        skill.putInt(4, 1);        // eReleaseWay
        skill.putInt(8, 2);        // n32UpgradeLevel
        skill.putInt(24, 1500);    // n32Cooldown
        skill.putInt(32, 7);       // lePassiveSkillTriggerType[0]
        skill.putInt(288, 600);    // n32TriggerRate
        skill.putInt(292, 0);      // n32TriggerInterval
        skill.put(296, (byte) 0);  // bIfAffectBuilding
        skill.put(297, (byte) 1);  // bIfAffectHero
        skill.put(298, (byte) 1);  // bIfAffectMonster
        skill.putInt(300, 2);      // ePassiveSkillTargetType
        skill.put(304, (byte) 0);  // bIfEffectOnDis
        skill.putInt(308, 99001);  // asStartSkillModelList[0]
        passive.loadPassitiveSkillCfgList(CSToSS.NotifyPassitiveSkillCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyPassitiveSkillCfgList)
                .addCfgBytes(ByteString.copyFrom(skill.array()))
                .build());

        passive.loadPassitiveEffectBloodSeekCfgList(effectMsg(
                CSToSS.NotifyPassitiveEffectBloodSeekCfgList.newBuilder()
                        .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyPassitiveEffectBloodSeekCfgList), 20, 82001));
        passive.loadPassitiveEffectReboundCfgList(effectMsg(
                CSToSS.NotifyPassitiveEffectReboundCfgList.newBuilder()
                        .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyPassitiveEffectReboundCfgList), 20, 82002));
        passive.loadPassitiveEffectReliveCfgList(effectMsg(
                CSToSS.NotifyPassitiveEffectReliveCfgList.newBuilder()
                        .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyPassitiveEffectReliveCfgList), 24, 82003));

        assertNotNull(passive.getConfig(81001), "被动技能 81001 应被注册");
        assertNotNull(passive.getPassiveEffectConfig(82001), "bloodseek 效果应被注册");
        assertNotNull(passive.getPassiveEffectConfig(82002), "rebound 效果应被注册");
        assertNotNull(passive.getPassiveEffectConfig(82003), "relive 效果应被注册");
    }

    private static CSToSS.NotifySkillModelEmitCfgList msg(CSToSS.NotifySkillModelEmitCfgList.Builder b, ByteBuffer buf) {
        return b.addCfgBytes(ByteString.copyFrom(buf.array())).build();
    }

    private static CSToSS.NotifySkillModelRangeCfgList msg(CSToSS.NotifySkillModelRangeCfgList.Builder b, ByteBuffer buf) {
        return b.addCfgBytes(ByteString.copyFrom(buf.array())).build();
    }

    private static CSToSS.NotifySkillModelLeadingCfgList msg(CSToSS.NotifySkillModelLeadingCfgList.Builder b, ByteBuffer buf) {
        return b.addCfgBytes(ByteString.copyFrom(buf.array())).build();
    }

    private static CSToSS.NotifySkillModelBufCfgList msg(CSToSS.NotifySkillModelBufCfgList.Builder b, ByteBuffer buf) {
        return b.addCfgBytes(ByteString.copyFrom(buf.array())).build();
    }

    private static CSToSS.NotifySkillModelSummonCfgList msg(CSToSS.NotifySkillModelSummonCfgList.Builder b, ByteBuffer buf) {
        return b.addCfgBytes(ByteString.copyFrom(buf.array())).build();
    }

    private static CSToSS.NotifySkillModelMoveCfgList msg(CSToSS.NotifySkillModelMoveCfgList.Builder b, ByteBuffer buf) {
        return b.addCfgBytes(ByteString.copyFrom(buf.array())).build();
    }

    private static CSToSS.NotifySkillModelSwitchCfgList msg(CSToSS.NotifySkillModelSwitchCfgList.Builder b, ByteBuffer buf) {
        return b.addCfgBytes(ByteString.copyFrom(buf.array())).build();
    }

    private static CSToSS.NotifySkillModelPurificationCfgList msg(CSToSS.NotifySkillModelPurificationCfgList.Builder b, ByteBuffer buf) {
        return b.addCfgBytes(ByteString.copyFrom(buf.array())).build();
    }

    private static CSToSS.NotifySkillModelLinkCfgList msg(CSToSS.NotifySkillModelLinkCfgList.Builder b, ByteBuffer buf) {
        return b.addCfgBytes(ByteString.copyFrom(buf.array())).build();
    }

    private static CSToSS.NotifyPassitiveEffectBloodSeekCfgList effectMsg(
            CSToSS.NotifyPassitiveEffectBloodSeekCfgList.Builder b, int size, int id) {
        ByteBuffer buf = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(0, id);
        buf.putInt(4, 50);   // baseValue / waitMilSec
        buf.putInt(8, 300);  // percent / baseHP
        return b.addCfgBytes(ByteString.copyFrom(buf.array())).build();
    }

    private static CSToSS.NotifyPassitiveEffectReboundCfgList effectMsg(
            CSToSS.NotifyPassitiveEffectReboundCfgList.Builder b, int size, int id) {
        ByteBuffer buf = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(0, id);
        buf.putInt(4, 60);
        buf.putInt(8, 200);
        return b.addCfgBytes(ByteString.copyFrom(buf.array())).build();
    }

    private static CSToSS.NotifyPassitiveEffectReliveCfgList effectMsg(
            CSToSS.NotifyPassitiveEffectReliveCfgList.Builder b, int size, int id) {
        ByteBuffer buf = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(0, id);
        buf.putInt(4, 5000); // n32WaitMilSec
        buf.putInt(8, 100);  // n32BaseHP
        return b.addCfgBytes(ByteString.copyFrom(buf.array())).build();
    }
}
