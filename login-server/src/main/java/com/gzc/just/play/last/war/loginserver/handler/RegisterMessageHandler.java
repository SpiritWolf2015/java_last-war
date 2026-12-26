package com.gzc.just.play.last.war.loginserver.handler;

import java.util.Map;
import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalActorRuntime;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.loginserver.service.AuthService;

/**
 * 注册消息处理器
 * 处理用户注册请求
 */
public class RegisterMessageHandler implements SimpleMessageHandler, LoginAuthOwnerSink {
    private static final Logger LOGGER = LoggerFactory.getLogger(RegisterMessageHandler.class);

    /** 进程全局 actor 命令投递入口，由图入口在启动后接线。 */
    private ProcessGlobalActorRuntime globalActor;

    @Inject
    AuthService authService;

    /**
     * 显式注入认证服务，替代容器对字段的隐式注入。
     *
     * @param authService 认证服务
     */
    public void configure(AuthService authService) {
        this.authService = authService;
    }

    private static final int REGISTER = 4003;

    /** 由图入口在全局 actor 启动后接线命令投递入口。 */
    public void setGlobalActor(ProcessGlobalActorRuntime globalActor) {
        this.globalActor = globalActor;
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：注册入站连接虚拟线程 → 进程全局 actor
        globalActor.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, new LoginAuthCommand(this, message, ctx));
    }

    /** 在进程全局 actor 线程内承接原动作链。 */
    @Override
    public void handleInOwnerThread(Object message, ChannelHandlerContext ctx) throws Exception {
        // 从消息中解析注册信息
        String username = extractUsername(message);
        String password = extractPassword(message);
        String email = extractEmail(message);

        // 验证输入
        if (username == null || username.trim().isEmpty() ||
            password == null || password.trim().isEmpty() ||
            email == null || email.trim().isEmpty()) {
            sendRegisterResponse(ctx, null, false, "Username, password and email are required");
            return;
        }

        // 验证用户名和密码格式
        if (!validateUsername(username)) {
            sendRegisterResponse(ctx, null, false, "Invalid username format");
            return;
        }

        if (!validatePassword(password)) {
            sendRegisterResponse(ctx, null, false, "Password must be at least 6 characters");
            return;
        }

        if (!validateEmail(email)) {
            sendRegisterResponse(ctx, null, false, "Invalid email format");
            return;
        }

        // 进行注册
        Map<String, Object> registerResult = authService.register(username, password, email);

        // 检查注册结果
        boolean success = (Boolean) registerResult.getOrDefault("success", false);
        String messageStr = (String) registerResult.getOrDefault("message", "Registration failed");

        // 发送注册响应
        if (success) {
            LOGGER.info("User {} registered successfully", username);
        } else {
            LOGGER.warn("Registration failed for user: {}, reason: {}", username, messageStr);
        }

        sendRegisterResponse(ctx, registerResult, success, messageStr);
    }

    private String extractUsername(Object message) {
        // 实际实现中应该从消息对象中解析用户名
        // 这里返回示例值
        return "newuser";
    }

    private String extractPassword(Object message) {
        // 实际实现中应该从消息对象中解析密码
        // 这里返回示例值
        return "newpass123";
    }

    private String extractEmail(Object message) {
        // 实际实现中应该从消息对象中解析邮箱
        // 这里返回示例值
        return "newuser@example.com";
    }

    private boolean validateUsername(String username) {
        // 用户名验证规则：3-20个字符，只包含字母、数字和下划线
        return username != null && username.matches("^[a-zA-Z0-9_]{3,20}$");
    }

    private boolean validatePassword(String password) {
        // 密码验证规则：至少6个字符
        return password != null && password.length() >= 6;
    }

    private boolean validateEmail(String email) {
        // 邮箱验证规则：基本邮箱格式
        return email != null && email.matches("^[\\w.-]+@[\\w.-]+\\.[a-zA-Z]{2,}$");
    }

    private void sendRegisterResponse(ChannelHandlerContext ctx, Map<String, Object> registerResult,
        boolean success, String message) {
        // 实际实现中应该构造并发送注册响应消息
        LOGGER.info("Sending register response: success={}, message={}", success, message);

        // 示例：打印注册结果内容（实际实现中应该将结果序列化为响应消息）
        if (success && registerResult != null) {
            LOGGER.debug("Register result content:");
            for (Map.Entry<String, Object> entry : registerResult.entrySet()) {
                if (!"password".equals(entry.getKey())) { // 不打印密码
                    LOGGER.debug("{}: {}", entry.getKey(), entry.getValue());
                }
            }
        }
    }

    @Override
    public int getMessageId() {
        return REGISTER;
    }

    @Override
    public String getName() {
        return "RegisterMessageHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
