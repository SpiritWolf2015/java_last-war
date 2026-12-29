package com.gzc.just.play.last.war.centralserver.config.cs;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.inject.Inject;

import com.google.protobuf.ByteString;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec;
import com.gzc.just.play.last.war.common.config.cs.SGoodsCfg;
import com.gzc.just.play.last.war.common.config.cs.SHeroCfg;
import com.gzc.just.play.last.war.common.config.cs.SNPCCfg;
import com.gzc.just.play.last.war.common.config.cs.SPassiveEffectCfg;
import com.gzc.just.play.last.war.common.config.cs.SPassiveSkillCfg;
import com.gzc.just.play.last.war.common.config.cs.SRobotAICfg;
import com.gzc.just.play.last.war.common.config.cs.SRobotAIPathCfg;
import com.gzc.just.play.last.war.common.config.cs.SSNewSkillCfg;
import com.gzc.just.play.last.war.common.config.cs.SShopCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelAccountCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelBufCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelEmitCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelLeadingCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelLinkCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelMoveCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelPurificationCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelRangeCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelSwitchCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModuleSummonCfg;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;

/**
 * CS→SS 配置扇出（移植 C++ CCSBattleMgr::OnMsgFromSS_AskAllCfgList 的 22 条下发）。
 *
 * wire 层保持 C++ 原样：每条消息用 repeated string cfg，消息 ID 与下发顺序不变；
 * cfg 元素的内容由 struct 裸内存改为 msgpack 字节串（带 1 字节格式版本前缀，见 ConfigPayloadCodec）。
 *
 * 尚未实现 Codec 的表会记录 warn 并跳过，待 Codec 补齐后自动纳入（扇出顺序已按原件排好）。
 */
public class CsCfgFanoutService implements ProcessService {

    private static final Logger LOGGER = LoggerFactory.getLogger(CsCfgFanoutService.class);

    private final CsCfgManager cfgManager;

    private final CsSkillCfgManager skillCfgManager;

    private final ConfigPayloadCodec codec;

    /**
     * 构造配置扇出服务，两张配置表由图注入，无状态编解码器由本类构造。
     *
     * @param cfgManager 主配置表
     * @param skillCfgManager 技能配置表
     */
    @Inject
    public CsCfgFanoutService(CsCfgManager cfgManager, CsSkillCfgManager skillCfgManager) {
        this(cfgManager, skillCfgManager, new ConfigPayloadCodec());
    }

    public CsCfgFanoutService(CsCfgManager cfgManager, CsSkillCfgManager skillCfgManager,
        ConfigPayloadCodec codec) {
        this.cfgManager = cfgManager;
        this.skillCfgManager = skillCfgManager;
        this.codec = codec;
    }

    /** 按 C++ 顺序下发全部配置表 */
    public void fanoutAll(ChannelHandlerContext ctx) {
        if (ctx == null || ctx.channel() == null || !ctx.channel().isActive()) {
            LOGGER.warn("[CsCfgFanout] channel inactive, skip fanout");
            return;
        }
        sendNpcCfg(ctx);
        sendHeroCfg(ctx);
        sendShopCfg(ctx);
        sendGoodsCfg(ctx);
        sendRobotAICfg(ctx);
        sendRobotAIPathCfg(ctx);
        sendNewSkillCfg(ctx);
        sendSkillModelCfgs(ctx);
        sendPassitiveCfgs(ctx);
        sendGameLogSwitch(ctx);
        LOGGER.info("[CsCfgFanout] fanout finished");
    }

    private void sendNpcCfg(ChannelHandlerContext ctx) {
        List<byte[]> payloads = new ArrayList<>();
        for (SNPCCfg cfg : cfgManager.getNpcCfgMap().values()) {
            payloads.add(codec.encode(cfg));
        }
        sendCfgList(ctx, CSToSS.MsgId.eMsgToSSFromCS_NotifyNPCCfgList_VALUE, payloads, "NPC");
    }

    private void sendHeroCfg(ChannelHandlerContext ctx) {
        List<byte[]> payloads = new ArrayList<>();
        for (SHeroCfg cfg : cfgManager.getHeroCfgMap().values()) {
            payloads.add(codec.encode(cfg));
        }
        sendCfgList(ctx, CSToSS.MsgId.eMsgToSSFromCS_NotifyHeroCfgList_VALUE, payloads, "Hero");
    }

    private void sendShopCfg(ChannelHandlerContext ctx) {
        List<byte[]> payloads = new ArrayList<>();
        for (SShopCfg cfg : cfgManager.getShopCfgMap().values()) {
            payloads.add(codec.encode(cfg));
        }
        sendCfgList(ctx, CSToSS.MsgId.eMsgToSSFromCS_NotifyShopCfgList_VALUE, payloads, "Shop");
    }

    private void sendGoodsCfg(ChannelHandlerContext ctx) {
        List<byte[]> payloads = new ArrayList<>();
        for (SGoodsCfg cfg : cfgManager.getGoodsCfgMap().values()) {
            payloads.add(codec.encode(cfg));
        }
        sendCfgList(ctx, CSToSS.MsgId.eMsgToSSFromCS_NotifyGoodsCfgList_VALUE, payloads, "Goods");
    }

    private void sendRobotAICfg(ChannelHandlerContext ctx) {
        List<byte[]> payloads = new ArrayList<>();
        for (SRobotAICfg cfg : cfgManager.getRobotAICfgs()) {
            payloads.add(codec.encode(cfg));
        }
        sendCfgList(ctx, CSToSS.MsgId.eMsgToSSFromCS_NotifyRobotAICfgList_VALUE, payloads, "RobotAI");
    }

    private void sendRobotAIPathCfg(ChannelHandlerContext ctx) {
        List<byte[]> payloads = new ArrayList<>();
        for (SRobotAIPathCfg cfg : cfgManager.getRobotAIPathCfgMap().values()) {
            payloads.add(codec.encode(cfg));
        }
        sendCfgList(ctx, CSToSS.MsgId.eMsgToSSFromCS_NotifyRobotAIPathCfgList_VALUE, payloads, "RobotPath");
    }

    private void sendNewSkillCfg(ChannelHandlerContext ctx) {
        List<byte[]> payloads = new ArrayList<>();
        for (SSNewSkillCfg cfg : skillCfgManager.getNewSkillCfgMap().values()) {
            payloads.add(codec.encode(cfg));
        }
        sendCfgList(ctx, CSToSS.MsgId.eMsgToSSFromCS_NotifyNewSkillCfgList_VALUE, payloads, "NewSkill");
    }

    private void sendSkillModelCfgs(ChannelHandlerContext ctx) {
        sendAccountCfg(ctx);
        sendLeadingCfg(ctx);
        sendEmitCfg(ctx);
        sendRangeCfg(ctx);
        sendBufCfg(ctx);
        sendSummonCfg(ctx);
        sendMoveCfg(ctx);
        sendSwitchCfg(ctx);
        sendPurificationCfg(ctx);
        sendLinkCfg(ctx);
    }

    private void sendPassitiveCfgs(ChannelHandlerContext ctx) {
        List<byte[]> passives = new ArrayList<>();
        for (SPassiveSkillCfg cfg : skillCfgManager.getPassiveSkillCfgMap().values()) {
            passives.add(codec.encode(cfg));
        }
        sendCfgList(ctx, CSToSS.MsgId.eMsgToSSFromCS_NotifyPassitiveSkillCfgList_VALUE, passives, "PassitiveSkill");
        sendPassiveEffectCfgList(ctx, skillCfgManager.getBloodSeekCfgMap(),
            CSToSS.MsgId.eMsgToSSFromCS_NotifyPassitiveEffectBloodSeekCfgList_VALUE, "BloodSeek");
        sendPassiveEffectCfgList(ctx, skillCfgManager.getReboundCfgMap(),
            CSToSS.MsgId.eMsgToSSFromCS_NotifyPassitiveEffectReboundCfgList_VALUE, "Rebound");
        sendPassiveEffectCfgList(ctx, skillCfgManager.getReliveCfgMap(),
            CSToSS.MsgId.eMsgToSSFromCS_NotifyPassitiveEffectReliveCfgList_VALUE, "Relive");
    }

    /**
     * bloodseek / rebound / relive 共用 SPassiveEffectCfg POJO（三张表字段在 C++ 里是同一 struct 的
     * 不同解释）。旧实现靠两套 offset 只写各自子集，msgpack 编码整份 POJO，未使用字段保持 0，
     * 接收端按表类型各取所需，因此不再需要区分 relive 分支。
     */
    private void sendPassiveEffectCfgList(ChannelHandlerContext ctx, Map<Integer, SPassiveEffectCfg> source,
        int msgId, String name) {
        List<byte[]> payloads = new ArrayList<>();
        for (SPassiveEffectCfg cfg : source.values()) {
            payloads.add(codec.encode(cfg));
        }
        sendCfgList(ctx, msgId, payloads, name);
    }

    private void sendAccountCfg(ChannelHandlerContext ctx) {
        List<byte[]> payloads = new ArrayList<>();
        for (SSkillModelAccountCfg cfg : skillCfgManager.getAccountCfgMap().values()) {
            payloads.add(codec.encode(cfg));
        }
        sendCfgList(ctx, CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelAccountCfgCfgList_VALUE, payloads,
            "SkillModelAccount");
    }

    private void sendLeadingCfg(ChannelHandlerContext ctx) {
        List<byte[]> payloads = new ArrayList<>();
        for (SSkillModelLeadingCfg cfg : skillCfgManager.getLeadingCfgMap().values()) {
            payloads.add(codec.encode(cfg));
        }
        sendCfgList(ctx, CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelLeadingCfgList_VALUE, payloads,
            "SkillModelLeading");
    }

    private void sendEmitCfg(ChannelHandlerContext ctx) {
        List<byte[]> payloads = new ArrayList<>();
        for (SSkillModelEmitCfg cfg : skillCfgManager.getEmitCfgMap().values()) {
            payloads.add(codec.encode(cfg));
        }
        sendCfgList(ctx, CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelEmitCfgList_VALUE, payloads, "SkillModelEmit");
    }

    private void sendRangeCfg(ChannelHandlerContext ctx) {
        List<byte[]> payloads = new ArrayList<>();
        for (SSkillModelRangeCfg cfg : skillCfgManager.getRangeCfgMap().values()) {
            payloads.add(codec.encode(cfg));
        }
        sendCfgList(ctx, CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelRangeCfgList_VALUE, payloads, "SkillModelRange");
    }

    private void sendBufCfg(ChannelHandlerContext ctx) {
        List<byte[]> payloads = new ArrayList<>();
        for (SSkillModelBufCfg cfg : skillCfgManager.getBufCfgMap().values()) {
            payloads.add(codec.encode(cfg));
        }
        sendCfgList(ctx, CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelBufCfgList_VALUE, payloads, "SkillModelBuf");
    }

    private void sendSummonCfg(ChannelHandlerContext ctx) {
        List<byte[]> payloads = new ArrayList<>();
        for (SSkillModuleSummonCfg cfg : skillCfgManager.getSummonCfgMap().values()) {
            payloads.add(codec.encode(cfg));
        }
        sendCfgList(ctx, CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelSummonCfgList_VALUE, payloads, "SkillModelSummon");
    }

    private void sendMoveCfg(ChannelHandlerContext ctx) {
        List<byte[]> payloads = new ArrayList<>();
        for (SSkillModelMoveCfg cfg : skillCfgManager.getMoveCfgMap().values()) {
            payloads.add(codec.encode(cfg));
        }
        sendCfgList(ctx, CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelMoveCfgList_VALUE, payloads, "SkillModelMove");
    }

    private void sendSwitchCfg(ChannelHandlerContext ctx) {
        List<byte[]> payloads = new ArrayList<>();
        for (SSkillModelSwitchCfg cfg : skillCfgManager.getSwitchCfgMap().values()) {
            payloads.add(codec.encode(cfg));
        }
        sendCfgList(ctx, CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelSwitchCfgList_VALUE, payloads, "SkillModelSwitch");
    }

    private void sendPurificationCfg(ChannelHandlerContext ctx) {
        List<byte[]> payloads = new ArrayList<>();
        for (SSkillModelPurificationCfg cfg : skillCfgManager.getPurificationCfgMap().values()) {
            payloads.add(codec.encode(cfg));
        }
        sendCfgList(ctx, CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelPurificationCfgList_VALUE, payloads,
            "SkillModelPurification");
    }

    private void sendLinkCfg(ChannelHandlerContext ctx) {
        List<byte[]> payloads = new ArrayList<>();
        for (SSkillModelLinkCfg cfg : skillCfgManager.getLinkCfgMap().values()) {
            payloads.add(codec.encode(cfg));
        }
        sendCfgList(ctx, CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelLinkCfgList_VALUE, payloads, "SkillModelLink");
    }

    /**
     * SSGameFuncSwitch 是结构化消息（C++ 逐字段 set，不走 memcpy）。
     *
     * <p>对齐 C++ {@code CSBattleMgr.cpp:688-698}：六字段全部来自 {@code CSGlobalCfg.cfg}
     * （log=1、gm=1、solder=1、monster=1、altar=1、refreshTime=120000）。
     * SS 接收侧逐字段 {@code >0} 转 bool，若此处漏发任一字段，对应出生路会被默认全关的门控关死，
     * 因此六字段 SHALL 与本方法同批维护，SHALL NOT 只留 msgid。
     */
    private void sendGameLogSwitch(ChannelHandlerContext ctx) {
        CSToSS.SSGameFuncSwitch msg = CSToSS.SSGameFuncSwitch.newBuilder()
            .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySSGameSwitch)
            .setLogWitch(CsConfigConsts.SS_FUNC_SWITCH_ON)
            .setGmWitch(CsConfigConsts.SS_FUNC_SWITCH_ON)
            .setSolderwitch(CsConfigConsts.SS_FUNC_SWITCH_ON)
            .setMonsterwitch(CsConfigConsts.SS_FUNC_SWITCH_ON)
            .setAltarsolderwitch(CsConfigConsts.SS_FUNC_SWITCH_ON)
            .setLogrefshtime(CsConfigConsts.SS_LOG_REFRESH_TIME_MILLIS)
            .build();
        NetUtils.sendMsg(ctx.channel(), CSToSS.MsgId.eMsgToSSFromCS_NotifySSGameSwitch_VALUE, msg);
        LOGGER.info("[CsCfgFanout] sent SSGameFuncSwitch");
    }

    private void sendCfgList(ChannelHandlerContext ctx, int msgId, List<byte[]> payloads, String name) {
        if (payloads.isEmpty()) {
            LOGGER.warn("[CsCfgFanout] {} cfg empty, skip msgId={}", name, msgId);
            return;
        }
        com.google.protobuf.MessageLite message = buildCfgListMessage(msgId, payloads);
        if (message == null) {
            LOGGER.warn("[CsCfgFanout] unsupported cfg list msgId={} ({})", msgId, name);
            return;
        }
        NetUtils.sendMsg(ctx.channel(), msgId, message);
        LOGGER.info("[CsCfgFanout] sent {} cfg: msgId={}, count={}", name, msgId, payloads.size());
    }

    /**
     * 按 msgId 组装对应的 Notify*CfgList。
     *
     * cfg 在 proto 里是 repeated string（与 C++ 原件一致），但承载的是 struct 裸内存：
     * proto2 下必须用 addCfgBytes 写入，序列化时才原样保留字节（走 UTF-8 编码会损坏数据）。
     */
    com.google.protobuf.MessageLite buildCfgListMessage(int msgId, List<byte[]> payloads) {
        if (msgId == CSToSS.MsgId.eMsgToSSFromCS_NotifyNPCCfgList_VALUE) {
            CSToSS.NotifyNPCCfgList.Builder builder = CSToSS.NotifyNPCCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyNPCCfgList);
            for (byte[] payload : payloads) {
                builder.addCfgBytes(ByteString.copyFrom(payload));
            }
            return builder.build();
        }
        if (msgId == CSToSS.MsgId.eMsgToSSFromCS_NotifyHeroCfgList_VALUE) {
            CSToSS.NotifyHeroCfgList.Builder builder = CSToSS.NotifyHeroCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyHeroCfgList);
            for (byte[] payload : payloads) {
                builder.addCfgBytes(ByteString.copyFrom(payload));
            }
            return builder.build();
        }
        if (msgId == CSToSS.MsgId.eMsgToSSFromCS_NotifyShopCfgList_VALUE) {
            CSToSS.NotifyShopCfgList.Builder builder = CSToSS.NotifyShopCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyShopCfgList);
            for (byte[] payload : payloads) {
                builder.addCfgBytes(ByteString.copyFrom(payload));
            }
            return builder.build();
        }
        if (msgId == CSToSS.MsgId.eMsgToSSFromCS_NotifyGoodsCfgList_VALUE) {
            CSToSS.NotifyGoodsCfgList.Builder builder = CSToSS.NotifyGoodsCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyGoodsCfgList);
            for (byte[] payload : payloads) {
                builder.addCfgBytes(ByteString.copyFrom(payload));
            }
            return builder.build();
        }
        if (msgId == CSToSS.MsgId.eMsgToSSFromCS_NotifyRobotAICfgList_VALUE) {
            CSToSS.NotifyRobotAICfgList.Builder builder = CSToSS.NotifyRobotAICfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyRobotAICfgList);
            for (byte[] payload : payloads) {
                builder.addCfgBytes(ByteString.copyFrom(payload));
            }
            return builder.build();
        }
        if (msgId == CSToSS.MsgId.eMsgToSSFromCS_NotifyRobotAIPathCfgList_VALUE) {
            CSToSS.NotifyRobotAIPathCfgList.Builder builder = CSToSS.NotifyRobotAIPathCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyRobotAIPathCfgList);
            for (byte[] payload : payloads) {
                builder.addCfgBytes(ByteString.copyFrom(payload));
            }
            return builder.build();
        }
        if (msgId == CSToSS.MsgId.eMsgToSSFromCS_NotifyNewSkillCfgList_VALUE) {
            CSToSS.NotifyNewSkillCfgList.Builder builder = CSToSS.NotifyNewSkillCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyNewSkillCfgList);
            for (byte[] payload : payloads) {
                builder.addCfgBytes(ByteString.copyFrom(payload));
            }
            return builder.build();
        }
        if (msgId == CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelAccountCfgCfgList_VALUE) {
            CSToSS.NotifySkillModelAccountCfgCfgList.Builder builder =
                CSToSS.NotifySkillModelAccountCfgCfgList.newBuilder()
                    .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelAccountCfgCfgList);
            for (byte[] payload : payloads) {
                builder.addCfgBytes(ByteString.copyFrom(payload));
            }
            return builder.build();
        }
        if (msgId == CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelEmitCfgList_VALUE) {
            CSToSS.NotifySkillModelEmitCfgList.Builder builder = CSToSS.NotifySkillModelEmitCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelEmitCfgList);
            for (byte[] payload : payloads) {
                builder.addCfgBytes(ByteString.copyFrom(payload));
            }
            return builder.build();
        }
        if (msgId == CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelRangeCfgList_VALUE) {
            CSToSS.NotifySkillModelRangeCfgList.Builder builder = CSToSS.NotifySkillModelRangeCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelRangeCfgList);
            for (byte[] payload : payloads) {
                builder.addCfgBytes(ByteString.copyFrom(payload));
            }
            return builder.build();
        }
        if (msgId == CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelLeadingCfgList_VALUE) {
            CSToSS.NotifySkillModelLeadingCfgList.Builder builder = CSToSS.NotifySkillModelLeadingCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelLeadingCfgList);
            for (byte[] payload : payloads) {
                builder.addCfgBytes(ByteString.copyFrom(payload));
            }
            return builder.build();
        }
        if (msgId == CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelBufCfgList_VALUE) {
            CSToSS.NotifySkillModelBufCfgList.Builder builder = CSToSS.NotifySkillModelBufCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelBufCfgList);
            for (byte[] payload : payloads) {
                builder.addCfgBytes(ByteString.copyFrom(payload));
            }
            return builder.build();
        }
        if (msgId == CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelSummonCfgList_VALUE) {
            CSToSS.NotifySkillModelSummonCfgList.Builder builder = CSToSS.NotifySkillModelSummonCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelSummonCfgList);
            for (byte[] payload : payloads) {
                builder.addCfgBytes(ByteString.copyFrom(payload));
            }
            return builder.build();
        }
        if (msgId == CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelMoveCfgList_VALUE) {
            CSToSS.NotifySkillModelMoveCfgList.Builder builder = CSToSS.NotifySkillModelMoveCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelMoveCfgList);
            for (byte[] payload : payloads) {
                builder.addCfgBytes(ByteString.copyFrom(payload));
            }
            return builder.build();
        }
        if (msgId == CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelSwitchCfgList_VALUE) {
            CSToSS.NotifySkillModelSwitchCfgList.Builder builder = CSToSS.NotifySkillModelSwitchCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelSwitchCfgList);
            for (byte[] payload : payloads) {
                builder.addCfgBytes(ByteString.copyFrom(payload));
            }
            return builder.build();
        }
        if (msgId == CSToSS.MsgId.eMsgToSSFromCS_NotifyPassitiveSkillCfgList_VALUE) {
            CSToSS.NotifyPassitiveSkillCfgList.Builder builder = CSToSS.NotifyPassitiveSkillCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyPassitiveSkillCfgList);
            for (byte[] payload : payloads) {
                builder.addCfgBytes(ByteString.copyFrom(payload));
            }
            return builder.build();
        }
        if (msgId == CSToSS.MsgId.eMsgToSSFromCS_NotifyPassitiveEffectBloodSeekCfgList_VALUE) {
            CSToSS.NotifyPassitiveEffectBloodSeekCfgList.Builder builder =
                CSToSS.NotifyPassitiveEffectBloodSeekCfgList.newBuilder()
                    .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyPassitiveEffectBloodSeekCfgList);
            for (byte[] payload : payloads) {
                builder.addCfgBytes(ByteString.copyFrom(payload));
            }
            return builder.build();
        }
        if (msgId == CSToSS.MsgId.eMsgToSSFromCS_NotifyPassitiveEffectReboundCfgList_VALUE) {
            CSToSS.NotifyPassitiveEffectReboundCfgList.Builder builder =
                CSToSS.NotifyPassitiveEffectReboundCfgList.newBuilder()
                    .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyPassitiveEffectReboundCfgList);
            for (byte[] payload : payloads) {
                builder.addCfgBytes(ByteString.copyFrom(payload));
            }
            return builder.build();
        }
        if (msgId == CSToSS.MsgId.eMsgToSSFromCS_NotifyPassitiveEffectReliveCfgList_VALUE) {
            CSToSS.NotifyPassitiveEffectReliveCfgList.Builder builder =
                CSToSS.NotifyPassitiveEffectReliveCfgList.newBuilder()
                    .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyPassitiveEffectReliveCfgList);
            for (byte[] payload : payloads) {
                builder.addCfgBytes(ByteString.copyFrom(payload));
            }
            return builder.build();
        }
        if (msgId == CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelPurificationCfgList_VALUE) {
            CSToSS.NotifySkillModelPurificationCfgList.Builder builder =
                CSToSS.NotifySkillModelPurificationCfgList.newBuilder()
                    .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelPurificationCfgList);
            for (byte[] payload : payloads) {
                builder.addCfgBytes(ByteString.copyFrom(payload));
            }
            return builder.build();
        }
        if (msgId == CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelLinkCfgList_VALUE) {
            CSToSS.NotifySkillModelLinkCfgList.Builder builder = CSToSS.NotifySkillModelLinkCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelLinkCfgList);
            for (byte[] payload : payloads) {
                builder.addCfgBytes(ByteString.copyFrom(payload));
            }
            return builder.build();
        }
        return null;
    }

    /** 供自检使用：当前已实现 Codec 的表与条目数 */
    public Map<String, Integer> fanoutSnapshot() {
        Map<String, Integer> snapshot = new java.util.LinkedHashMap<>();
        snapshot.put("npc", cfgManager.getNpcCfgMap().size());
        snapshot.put("hero", cfgManager.getHeroCfgMap().size());
        snapshot.put("shop", cfgManager.getShopCfgMap().size());
        snapshot.put("goods", cfgManager.getGoodsCfgMap().size());
        snapshot.put("robotAI", cfgManager.getRobotAICfgs().size());
        snapshot.put("robotPath", cfgManager.getRobotAIPathCfgMap().size());
        return snapshot;
    }
}
