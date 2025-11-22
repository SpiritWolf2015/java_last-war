package com.gzc.just.play.last.war.centralserver.handler;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.serializer.ProtobufDeserializer;
import com.gzc.just.play.last.war.common.serializer.MessageDeserializer;
import com.gzc.just.play.last.war.centralserver.service.ServerStatusService;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 涓蹇冩湇鍔″櫒鐘舵佸勭悊鍣
 * 澶勭悊鑾峰彇涓蹇冩湇鍔″櫒鐘舵佺殑娑堟伅
 */
@Component
public class ServerStatusHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(ServerStatusHandler.class);
    
    @Autowired
    private ServerStatusService serverStatusService;
    
    private static final int SERVER_STATUS = 3001;
    
    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        // 鑾峰彇涓蹇冩湇鍔″櫒鐘舵
        Map<String, Object> serverStatus = serverStatusService.getServerStatus();
        
        // 鍙戦佹湇鍔″櫒鐘舵佸搷搴
        sendServerStatusResponse(ctx, serverStatus, true, "Server status retrieved successfully");
        
        logger.info("Client requested central server status");
    }
    
    private void sendServerStatusResponse(ChannelHandlerContext ctx, Map<String, Object> serverStatus, 
                                        boolean success, String message) {
        // 瀹為檯瀹炵幇涓搴旇ユ瀯閫犲苟鍙戦佹湇鍔″櫒鐘舵佸搷搴旀秷鎭
        logger.info("Sending server status response: success={}, message={}", success, message);
        
        // 绀轰緥锛氭墦鍗版湇鍔″櫒鐘舵佸唴瀹癸紙瀹為檯瀹炵幇涓搴旇ュ皢鐘舵佸簭鍒楀寲涓哄搷搴旀秷鎭锛
        if (success && serverStatus != null) {
            logger.debug("Server status content:");
            for (Map.Entry<String, Object> entry : serverStatus.entrySet()) {
                logger.debug("{}: {}", entry.getKey(), entry.getValue());
            }
        }
    }

    @Override
    public int getMessageId() {
        return SERVER_STATUS;
    }
    
    @Override
    public String getName() {
        return "CentralServerStatusHandler";
    }
    
    @Override
    public MessageDeserializer getDeserializer() {
        // 杩斿洖鍙嶅簭鍒楀寲鍣
        return new ProtobufDeserializer<>(Object.class, SERVER_STATUS, bytes -> {
            // 瀹為檯瀹炵幇涓搴旇ユ牴鎹鍏蜂綋鐨勬秷鎭绫诲瀷杩涜屽弽搴忓垪鍖
            // 杩欓噷鍙鏄绀轰緥锛岃繑鍥瀗ull
            return null;
        });
    }
    
    @Override
    public Logger getLogger() {
        return logger;
    }
}