package com.gzc.just.play.last.war.sceneserver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import com.gzc.just.play.last.war.common.scanner.MessageDeserializerScanner;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS;
import com.gzc.just.play.last.war.sceneserver.config.SceneServerDeserializerConfig;

/**
 * 场景服心跳与选英雄反序列化登记的语义锁。
 *
 * <p>这三个 handler 由 SceneServer 自己注册，其 config 集合不含 Gate 侧配置，
 * 任一登记缺失都会让 {@code checkMissingDeserializers} 在启动时硬性失败。</p>
 */
@DisplayName("场景服：心跳与选英雄反序列化登记语义锁")
class SceneHeartbeatHeroDeserializerContractTest {

    private static final int MSG_ID_GS_PING = 16385;

    private static final int MSG_ID_TRY_SELECT_HERO = 16505;

    private static final int MSG_ID_SELECT_HERO = 16506;

    private static final String CONFIG_PATH = "scene-server/src/main/java/com/gzc/just/play/last/war/"
        + "sceneserver/config/SceneServerDeserializerConfig.java";

    @Test
    @DisplayName("16385 SHALL 登记为 GSToSS.AskPing（GS->SS 心跳）")
    void gsPingShallBeRegistered() {
        assertDeserializer(MSG_ID_GS_PING, GSToSS.AskPing.class, "GsToSsAskPingDeserializer");
    }

    @Test
    @DisplayName("16505 SHALL 登记为 GCToSS.TrySeleceHero")
    void trySelectHeroShallBeRegistered() {
        assertDeserializer(MSG_ID_TRY_SELECT_HERO, GCToSS.TrySeleceHero.class, "AskTrySelectHeroDeserializer");
    }

    @Test
    @DisplayName("16506 SHALL 登记为 GCToSS.SelectHero")
    void selectHeroShallBeRegistered() {
        assertDeserializer(MSG_ID_SELECT_HERO, GCToSS.SelectHero.class, "AskSelectHeroDeserializer");
    }

    @Test
    @DisplayName("启动自检口径：scanner 按 scene-server 模块能查到三个反序列化器")
    void startupCheckShallFindAll() {
        MessageDeserializerScanner scanner =
            new MessageDeserializerScanner(List.of(new SceneServerDeserializerConfig()));
        assertNotNull(scanner.getDeserializer(MSG_ID_GS_PING, "scene-server"));
        assertNotNull(scanner.getDeserializer(MSG_ID_TRY_SELECT_HERO, "scene-server"));
        assertNotNull(scanner.getDeserializer(MSG_ID_SELECT_HERO, "scene-server"));
    }

    @Test
    @DisplayName("源码锁：SHALL NOT 把登记重新整块注释掉")
    void registrationsShallNotBeCommentedOut() throws Exception {
        Path current = Paths.get("").toAbsolutePath();
        for (int i = 0; i < 4 && current != null; i++) {
            if (Files.isRegularFile(current.resolve("common/pom.xml"))) {
                String source = Files.readString(current.resolve(CONFIG_PATH));
                assertFalse(source.contains("为避免在 AllInOne 下出现"),
                    "SHALL NOT 恢复旧注释块的理由说明");
                assertFalse(source.contains("\"AskPingSSDeserializer\""),
                    "AskPingSS 由 ReportGCMsg 手动解析，SHALL NOT 重新登记");
                return;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate repo root");
    }

    private static void assertDeserializer(int msgId, Class<?> messageType, String name) {
        boolean found = false;
        for (MessageDeserializer deserializer
            : SceneServerDeserializerConfig.class.getAnnotationsByType(MessageDeserializer.class)) {
            if (deserializer.messageId() == msgId) {
                assertEquals(messageType, deserializer.messageType(), msgId + " 的消息类型 SHALL 与 handler 期望一致");
                assertEquals("scene-server", deserializer.module(), msgId + " SHALL 登记在 scene-server 模块");
                assertEquals(name, deserializer.name(), msgId + " SHALL 沿用现有命名风格");
                found = true;
            }
        }
        assertTrue(found, msgId + " SHALL 有反序列化器，否则 checkMissingDeserializers 启动失败");
    }
}
