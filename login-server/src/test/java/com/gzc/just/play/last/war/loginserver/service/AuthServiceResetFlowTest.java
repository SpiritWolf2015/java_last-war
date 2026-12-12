package com.gzc.just.play.last.war.loginserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** 密码重置完整流程的定向单测（场景 C1.1），用反射读取服务内部生成的验证码。 */
class AuthServiceResetFlowTest {

    /** 请求重置 → 校验验证码 → 重置密码 → 清除会话与重置请求。 */
    @Test
    void shouldCompleteResetFlow() throws Exception {
        AuthService service = new AuthService();
        Map<String, Object> login = service.authenticate("neo", "secret1");
        long userId = ((Number) login.get("userId")).longValue();
        String email = "neo@auto-generated.local";

        Map<String, Object> request = service.requestPasswordReset(email);
        assertEquals(true, request.get("success"));
        String code = resetCode(service, email);

        Map<String, Object> verify = service.verifyResetCode(email, code);
        assertEquals(true, verify.get("success"));
        assertEquals("Verification code valid", verify.get("message"));
        assertEquals(request.get("resetToken"), verify.get("resetToken"));

        Map<String, Object> reset = service.resetPassword(email, code, "newsecret");
        assertEquals(true, reset.get("success"));
        assertEquals(0, service.getOnlineUserCount());
        assertFalse(resetRequests(service).containsKey(email));

        // 重置后旧令牌失效，新密码可用于重新认证。
        Map<String, Object> invalidToken = service.validateToken((String) login.get("token"));
        assertEquals(false, invalidToken.get("valid"));
        assertEquals(true, service.authenticate("neo", "newsecret").get("success"));
        assertEquals(userId, ((Number) service.authenticate("neo", "newsecret").get("userId")).longValue());
    }

    /** 重复校验与错误验证码不破坏已验证状态。 */
    @Test
    void shouldRejectWrongCodeAfterRequest() throws Exception {
        AuthService service = new AuthService();
        service.register("neo", "secret1", "neo@example.com");
        service.requestPasswordReset("neo");
        String code = resetCode(service, "neo@example.com");

        Map<String, Object> wrong = service.verifyResetCode("neo@example.com", "000000");
        assertFalse((Boolean) wrong.get("success"));
        Map<String, Object> ok = service.verifyResetCode("neo@example.com", code);
        assertTrue((Boolean) ok.get("success"));
    }

    /** 读取服务内部生成的验证码。 */
    private static String resetCode(AuthService service, String email) throws Exception {
        return resetRequests(service).get(email).getVerificationCode();
    }

    /** 读取服务内部的重置请求表。 */
    @SuppressWarnings("unchecked")
    private static Map<String, PasswordResetInfo> resetRequests(AuthService service) throws Exception {
        Field field = AuthService.class.getDeclaredField("resetRequests");
        field.setAccessible(true);
        return (Map<String, PasswordResetInfo>) field.get(service);
    }
}
