package com.gzc.just.play.last.war.robot.handler;

import io.netty.channel.ChannelHandlerContext;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Random;
import java.util.concurrent.TimeUnit;

/**
 * Robot Ask Return Handler
 * 处理机器人询问相关的消息
 */
@Component
public class RobotAskRetHandler extends SimpleChannelInboundHandler {
    private static final Logger logger = LoggerFactory.getLogger(RobotAskRetHandler.class);
    private final Random random = new Random();

    @Override
    protected void handleMessage(Object message, ChannelHandlerContext ctx) throws Exception {
        if (message instanceof String) {
            String messageStr = (String) message;
            
            if (messageStr.startsWith("ANSWER:")) {
                String answer = messageStr.substring(7); // Remove "ANSWER:" prefix
                logger.info("Received answer: {}", answer);
                
                // Based on answer, decide next action
                processAnswer(ctx, answer);
            } else if (messageStr.startsWith("ASK_ERROR:")) {
                String error = messageStr.substring(10); // Remove "ASK_ERROR:" prefix
                logger.error("Ask error: {}", error);
                
                // Schedule another ask with different question
                scheduleAsk(ctx);
            } else {
                logger.debug("Received unknown ask message: {}", messageStr);
            }
        }
    }
    
    private void processAnswer(ChannelHandlerContext ctx, String answer) {
        // Simple logic to process answer and decide next action
        if (answer.contains("success") || answer.contains("completed")) {
            logger.info("Task completed successfully");
            // Schedule next task
            scheduleRandomTask(ctx);
        } else {
            logger.warn("Answer indicates issue: {}", answer);
            // Try to ask again
            scheduleAsk(ctx);
        }
    }
    
    private void scheduleAsk(ChannelHandlerContext ctx) {
        ctx.executor().schedule(() -> {
            if (ctx.channel().isActive()) {
                String question = generateRandomQuestion();
                ctx.writeAndFlush("ASK " + question);
                logger.debug("Scheduled ask: {}", question);
            }
        }, 5, TimeUnit.SECONDS);
    }
    
    private void scheduleRandomTask(ChannelHandlerContext ctx) {
        ctx.executor().schedule(() -> {
            if (ctx.channel().isActive()) {
                int task = random.nextInt(3);
                
                switch (task) {
                    case 0:
                        ctx.writeAndFlush("PING");
                        break;
                    case 1:
                        String question = generateRandomQuestion();
                        ctx.writeAndFlush("ASK " + question);
                        break;
                    case 2:
                        ctx.writeAndFlush("STATUS");
                        break;
                }
            }
        }, 3, TimeUnit.SECONDS);
    }
    
    private String generateRandomQuestion() {
        String[] questions = {
            "What is the server status?",
            "How many active users?",
            "What is the current time?",
            "Request game statistics"
        };
        
        return questions[random.nextInt(questions.length)];
    }
    
    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        try {
            handleMessage(msg, ctx);
        } catch (Exception e) {
            logger.error("Error handling message", e);
        }
    }
}