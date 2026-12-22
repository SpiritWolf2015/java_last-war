package com.gzc.just.play.last.war.centralserver.config.cs;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.w3c.dom.Element;

import com.gzc.just.play.last.war.common.config.cs.CfgXml;

/**
 * 开发解锁开关回归（Scenario S7 / S8）。
 *
 * <p>用 {@link MockedStatic} 替换 {@code CfgXml.loadRoot} 以构造缺节点 / 非法值 /
 * 配置缺失四种形态，{@code textOf} 仍走真实实现，保证判定口径与生产一致。</p>
 */
@DisplayName("DevUnlockCfgManager：Debug 总开关与缺失/非法值门控")
class DevUnlockCfgManagerTest {

    @Test
    @DisplayName("S7 Debug 关闭 SHALL 强制关闭 SkipGuide")
    void s7_debugOffShallForceSkipGuideOff() {
        Element root = element("<DevUnlockCfg><Debug>0</Debug><SkipGuide>1</SkipGuide>"
            + "<UnlockAllHeroes>0</UnlockAllHeroes><UnlockAllRunes>0</UnlockAllRunes>"
            + "<DebugNewUserMaxLevel>0</DebugNewUserMaxLevel></DevUnlockCfg>");
        DevUnlockCfgManager manager = new DevUnlockCfgManager();
        try (MockedStatic<CfgXml> mocked = mockStatic(CfgXml.class, CALLS_REAL_METHODS)) {
            mocked.when(() -> CfgXml.loadRoot(CsConfigConsts.DEV_UNLOCK_CFG_PATH)).thenReturn(root);
            manager.init();
        }
        assertFalse(manager.isSkipGuide(), "Debug=0 时 SkipGuide SHALL 被强制关闭");
    }

    @Test
    @DisplayName("S8 配置文件缺失 SHALL 视为关闭")
    void s8_missingConfigShallStayOff() {
        DevUnlockCfgManager manager = new DevUnlockCfgManager();
        try (MockedStatic<CfgXml> mocked = mockStatic(CfgXml.class, CALLS_REAL_METHODS)) {
            mocked.when(() -> CfgXml.loadRoot(CsConfigConsts.DEV_UNLOCK_CFG_PATH))
                .thenThrow(new IllegalStateException("Config resource not found"));
            manager.init();
        }
        assertFalse(manager.isSkipGuide(), "配置缺失 SHALL 保持关闭且不中断启动");
    }

    @Test
    @DisplayName("S8 缺少 SkipGuide 节点 SHALL 视为关闭")
    void s8_missingNodeShallStayOff() {
        Element root = element("<DevUnlockCfg><Debug>1</Debug></DevUnlockCfg>");
        DevUnlockCfgManager manager = new DevUnlockCfgManager();
        try (MockedStatic<CfgXml> mocked = mockStatic(CfgXml.class, CALLS_REAL_METHODS)) {
            mocked.when(() -> CfgXml.loadRoot(CsConfigConsts.DEV_UNLOCK_CFG_PATH)).thenReturn(root);
            manager.init();
        }
        assertFalse(manager.isSkipGuide(), "缺少节点 SHALL 记告警并保持关闭");
    }

    @Test
    @DisplayName("S8 非法值 SHALL 视为关闭")
    void s8_invalidValueShallStayOff() {
        Element root = element("<DevUnlockCfg><Debug>1</Debug>"
            + "<SkipGuide>notabool</SkipGuide></DevUnlockCfg>");
        DevUnlockCfgManager manager = new DevUnlockCfgManager();
        try (MockedStatic<CfgXml> mocked = mockStatic(CfgXml.class, CALLS_REAL_METHODS)) {
            mocked.when(() -> CfgXml.loadRoot(CsConfigConsts.DEV_UNLOCK_CFG_PATH)).thenReturn(root);
            manager.init();
        }
        assertFalse(manager.isSkipGuide(), "非法值 SHALL 记告警并保持关闭");
    }

    private Element element(String xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            return factory.newDocumentBuilder().parse(
                new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)))
                .getDocumentElement();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to build test config element", e);
        }
    }
}
