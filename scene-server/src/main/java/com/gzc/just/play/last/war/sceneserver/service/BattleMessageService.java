package com.gzc.just.play.last.war.sceneserver.service;

import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS;
import com.gzc.just.play.last.war.common.net.NetUtils;
import io.netty.channel.ChannelHandlerContext;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 战斗消息处理服务
 * 负责处理战斗相关的消息，如创建战斗、加入战斗、离开战斗等
 */
@Service
public class BattleMessageService {
    private static final Logger logger = LoggerFactory.getLogger(BattleMessageService.class);
    
    @Autowired
    private EnhancedBattleSessionManager enhancedBattleSessionManager;

    @Autowired
    private GateServerManager gateServerManager;

    /**
     * 处理创建战斗消息
     */
    public boolean handleCreateBattle(ChannelHandlerContext ctx, Long userId, int messageId, byte[] messageData) {
        try {
            // 从消息中解析战斗参数（这里是示例实现）
            String battleName = extractStringFromMessage(messageData, 8);
            BattleInfo.BattleType battleType = BattleInfo.BattleType.PVP; // 默认类型
            Integer mapId = extractIntFromMessage(messageData, 40); // 假设在40位置
            Integer maxPlayers = extractIntFromMessage(messageData, 44); // 假设在44位置
            
            if (maxPlayers == null || maxPlayers <= 0) {
                maxPlayers = 10; // 默认最大玩家数
            }
            
            // 创建战斗
            BattleInfo battle = enhancedBattleSessionManager.createBattle(battleType, mapId, maxPlayers);
            
            // 创建用户信息
            String playerName = "Player" + userId;
            BattleUserInfo userInfo = new BattleUserInfo();
            userInfo.setUserId(userId);
            userInfo.setNickname(playerName);
            
            // 将创建者加入战斗
            boolean joinSuccess = enhancedBattleSessionManager.addPlayerToBattle(battle.getBattleId(), userInfo);
            
            if (joinSuccess) {
                // 发送创建成功响应
                sendCreateBattleResponse(ctx, battle.getBattleId(), true, "Battle created successfully");
                logger.info("Player {} created and joined battle: {}", userId, battle.getBattleId());
                return true;
            } else {
                // 发送创建失败响应
                sendCreateBattleResponse(ctx, -1, false, "Failed to join battle after creation");
                logger.error("Player {} failed to join battle after creation: {}", userId, battle.getBattleId());
                return false;
            }
        } catch (Exception e) {
            logger.error("Error handling create battle message for user: " + userId, e);
            sendCreateBattleResponse(ctx, -1, false, "Error creating battle");
            return false;
        }
    }
    
    /**
     * 处理加入战斗消息
     */
    public boolean handleJoinBattle(ChannelHandlerContext ctx, Long userId, Long battleId, int messageId, byte[] messageData) {
        try {
            if (battleId == null) {
                sendJoinBattleResponse(ctx, false, "Invalid battle ID");
                return false;
            }
            
            // 获取玩家名称
            String playerName = extractStringFromMessage(messageData, 8);
            if (playerName == null || playerName.isEmpty()) {
                playerName = "Player" + userId;
            }
            
            // 创建用户信息
            BattleUserInfo userInfo = new BattleUserInfo();
            userInfo.setUserId(userId);
            userInfo.setNickname(playerName);
            
            // 将玩家加入战斗
            boolean success = enhancedBattleSessionManager.addPlayerToBattle(battleId, userInfo);
            
            if (success) {
                // 发送加入成功响应
                sendJoinBattleResponse(ctx, true, "Joined battle successfully");
                logger.info("Player {} joined battle: {}", userId, battleId);
                return true;
            } else {
                // 发送加入失败响应
                sendJoinBattleResponse(ctx, false, "Failed to join battle");
                logger.warn("Player {} failed to join battle: {}", userId, battleId);
                return false;
            }
        } catch (Exception e) {
            logger.error("Error handling join battle message for user: " + userId + ", battle: " + battleId, e);
            sendJoinBattleResponse(ctx, false, "Error joining battle");
            return false;
        }
    }

    // 辅助方法：从消息中提取字符串（示例实现）
    private String extractStringFromMessage(byte[] messageData, int offset) {
        try {
            if (messageData.length <= offset) {
                return null;
            }
            
            // 读取字符串长度（假设前4字节是长度）
            int length = 0;
            for (int i = 0; i < 4 && offset + i < messageData.length; i++) {
                length |= (messageData[offset + i] & 0xff) << (8 * i);
            }
            
            // 检查长度是否有效
            if (length <= 0 || offset + 4 + length > messageData.length) {
                return null;
            }
            
            // 读取字符串内容
            byte[] stringBytes = new byte[length];
            System.arraycopy(messageData, offset + 4, stringBytes, 0, length);
            return new String(stringBytes, "UTF-8");
        } catch (Exception e) {
            logger.error("Error extracting string from message", e);
            return null;
        }
    }
    
    // 辅助方法：从消息中提取整数（示例实现）
    private Integer extractIntFromMessage(byte[] messageData, int offset) {
        try {
            if (messageData.length < offset + 4) {
                return null;
            }
            
            int value = 0;
            for (int i = 0; i < 4; i++) {
                value |= (messageData[offset + i] & 0xff) << (8 * i);
            }
            return value;
        } catch (Exception e) {
            logger.error("Error extracting int from message", e);
            return null;
        }
    }
    
    // 以下为发送响应消息的方法，实际实现中应该根据具体的消息协议进行调整
    
    private void sendCreateBattleResponse(ChannelHandlerContext ctx, long battleId, boolean success, String message) {
        // 实际实现中应该构造并发送创建战斗响应消息
        logger.info("Sending create battle response: battleId={}, success={}, message={}", 
                   battleId, success, message);
    }
    
    private void sendJoinBattleResponse(ChannelHandlerContext ctx, boolean success, String message) {
        // 实际实现中应该构造并发送加入战斗响应消息
        logger.info("Sending join battle response: success={}, message={}", success, message);
    }
    
    private void sendLeaveBattleResponse(ChannelHandlerContext ctx, boolean success, String message) {
        // 实际实现中应该构造并发送离开战斗响应消息
        logger.info("Sending leave battle response: success={}, message={}", success, message);
    }
    
    private void sendStartBattleResponse(ChannelHandlerContext ctx, boolean success, String message) {
        // 实际实现中应该构造并发送开始战斗响应消息
        logger.info("Sending start battle response: success={}, message={}", success, message);
    }

    private BattleInfo.BattleType mapBattleType(CSToSS.CreateBattle.BattleType type) {
        if (type == null) {
            return BattleInfo.BattleType.PVP;
        }
        return switch (type) {
            case eBattleType_Guide1, eBattleType_Guide2 -> BattleInfo.BattleType.PVE;
            case eBattleType_Room, eBattleType_Match, eBattleType_Free -> BattleInfo.BattleType.PVP;
            default -> BattleInfo.BattleType.PVP;
        };
    }

    private void sendBattleBaseInfo(CSToSS.CreateBattle.CreateBattleUserInfo userInfo, long battleId, Integer mapId) {
        if (userInfo == null || !userInfo.hasUsernetinfo()) {
            return;
        }
        var netInfo = userInfo.getUsernetinfo();
        int gsId = netInfo.hasN32GSID() ? netInfo.getN32GSID() : -1;
        int gcNsId = netInfo.hasN32GCNSID() ? netInfo.getN32GCNSID() : -1;
        if (gsId < 0 || gcNsId < 0) {
            logger.warn("Missing net info for user guid={} while sending BattleBaseInfo", userInfo.getGuid());
            return;
        }
        var gsInfo = gateServerManager.getGateServer(gsId);
        if (gsInfo == null || gsInfo.getChannel() == null) {
            logger.warn("GateServer channel not found for gsId={} when sending BattleBaseInfo", gsId);
            return;
        }

        GSToGC.BattleBaseInfo baseInfo = GSToGC.BattleBaseInfo.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleBaseInfo)
            .setBattleid(battleId)
            .setIfReconnect(false)
            .setMapid(mapId == null ? 0 : mapId)
            .build();

        String msgStr = new String(baseInfo.toByteArray(), StandardCharsets.ISO_8859_1);

        SSToGS.OrderPostToGC.UserNetInfo toGc = SSToGS.OrderPostToGC.UserNetInfo.newBuilder()
            .setGcnid(gcNsId)
            .build();

        SSToGS.OrderPostToGC order = SSToGS.OrderPostToGC.newBuilder()
            .setMsgid(SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC)
            .addUsernetinfo(toGc)
            .setOthermsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleBaseInfo_VALUE)
            .setOthermsg(msgStr)
            .build();

        NetUtils.sendMsg(gsInfo.getChannel(), SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE, order);
    }
}

