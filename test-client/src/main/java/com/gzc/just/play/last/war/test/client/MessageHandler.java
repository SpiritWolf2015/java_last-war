package com.gzc.just.play.last.war.test.client;

import com.gzc.just.play.last.war.common.message.Message;
import com.gzc.just.play.last.war.common.message.MessageConstants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 测试客户端消息处理器
 */
@Slf4j
@Component
public class MessageHandler {
    
    @Autowired
    private TestNettyClient nettyClient;
    
    @Autowired
    private TestScenario testScenario;
    
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);
    
    @PostConstruct
    public void init() {
        // 启动测试场景
        scheduler.scheduleAtFixedRate(this::runTestScenario, 5, 10, TimeUnit.SECONDS);
    }
    
    /**
     * 处理连接成功事件
     */
    public void handleConnected() {
        log.info("Connected to server, sending login message");
        
        // 发送登录消息
        String loginInfo = "{\"username\":\"testuser\",\"password\":\"testpass\"}";
        byte[] loginData = loginInfo.getBytes(StandardCharsets.UTF_8);
        nettyClient.sendMessage(MessageConstants.CG_USER_LOGIN, loginData);
    }
    
    /**
     * 处理断开连接事件
     */
    public void handleDisconnected() {
        log.info("Disconnected from server");
    }
    
    /**
     * 处理接收到的消息
     */
    public void handleMessage(Message message) {
        int messageId = message.getMessageId();
        
        switch (messageId) {
            case MessageConstants.GS_USER_LOGIN_RESP:
                handleLoginResponse(message);
                break;
                
            case MessageConstants.GS_ENTER_BATTLE_RESP:
                handleEnterBattleResponse(message);
                break;
                
            case MessageConstants.GS_SELECT_HERO_RESP:
                handleSelectHeroResponse(message);
                break;
                
            case MessageConstants.GS_HEARTBEAT_RESP:
                handleHeartbeatResponse(message);
                break;
                
            default:
                log.debug("Unhandled message: messageId={}, length={}", messageId, message.getLength());
                break;
        }
    }
    
    /**
     * 处理登录响应
     */
    private void handleLoginResponse(Message message) {
        try {
            String response = new String(message.getBody(), StandardCharsets.UTF_8);
            log.info("Login response: {}", response);
            
            // 登录成功后，发送进入战斗消息
            String battleInfo = "{\"battleType\":1}";
            byte[] battleData = battleInfo.getBytes(StandardCharsets.UTF_8);
            nettyClient.sendMessage(MessageConstants.CG_ENTER_BATTLE, battleData);
            
        } catch (Exception e) {
            log.error("Error handling login response", e);
        }
    }
    
    /**
     * 处理进入战斗响应
     */
    private void handleEnterBattleResponse(Message message) {
        try {
            String response = new String(message.getBody(), StandardCharsets.UTF_8);
            log.info("Enter battle response: {}", response);
            
            // 进入战斗成功后，发送选择英雄消息
            String heroInfo = "{\"heroId\":101}";
            byte[] heroData = heroInfo.getBytes(StandardCharsets.UTF_8);
            nettyClient.sendMessage(MessageConstants.CG_SELECT_HERO, heroData);
            
        } catch (Exception e) {
            log.error("Error handling enter battle response", e);
        }
    }
    
    /**
     * 处理选择英雄响应
     */
    private void handleSelectHeroResponse(Message message) {
        try {
            String response = new String(message.getBody(), StandardCharsets.UTF_8);
            log.info("Select hero response: {}", response);
            
        } catch (Exception e) {
            log.error("Error handling select hero response", e);
        }
    }
    
    /**
     * 处理心跳响应
     */
    private void handleHeartbeatResponse(Message message) {
        log.debug("Received heartbeat response");
    }
    
    /**
     * 运行测试场景
     */
    private void runTestScenario() {
        log.info("Running test scenario");
        testScenario.execute();
    }
}