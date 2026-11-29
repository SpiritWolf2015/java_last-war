package com.gzc.just.play.last.war.centralserver.config.cs;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CS→SS 功能开关下发契约：六字段 SHALL 齐备。
 *
 * <p>SS 接收侧逐字段 {@code >0} 转 bool 且默认全关，漏发任一路会把对应出生路关死，
 * 因此本测试以源码形态锁定 {@code sendGameLogSwitch} 的六字段与常量取值。
 */
@DisplayName("CS 下发 SSGameFuncSwitch 六字段契约")
class CsFuncSwitchFanoutTest {

    private static final String FANOUT_REL =
        "com/gzc/just/play/last/war/centralserver/config/cs/CsCfgFanoutService.java";

    private static final String CONSTS_REL =
        "com/gzc/just/play/last/war/centralserver/config/cs/CsConfigConsts.java";

    @Test
    @DisplayName("sendGameLogSwitch SHALL 逐字段 set 六个开关")
    void fanoutCarriesAllSixFields() throws IOException {
        String method = sendGameLogSwitchBody();
        assertTrue(method.contains(".setLogWitch(CsConfigConsts.SS_FUNC_SWITCH_ON)"), "log_witch SHALL be set");
        assertTrue(method.contains(".setGmWitch(CsConfigConsts.SS_FUNC_SWITCH_ON)"), "gm_witch SHALL be set");
        assertTrue(method.contains(".setSolderwitch(CsConfigConsts.SS_FUNC_SWITCH_ON)"), "solderwitch SHALL be set");
        assertTrue(method.contains(".setMonsterwitch(CsConfigConsts.SS_FUNC_SWITCH_ON)"), "monsterwitch SHALL be set");
        assertTrue(method.contains(".setAltarsolderwitch(CsConfigConsts.SS_FUNC_SWITCH_ON)"),
            "altarsolderwitch SHALL be set");
        assertTrue(method.contains(".setLogrefshtime(CsConfigConsts.SS_LOG_REFRESH_TIME_MILLIS)"),
            "logrefshtime SHALL be set");
    }

    @Test
    @DisplayName("常量值 SHALL 对齐 C++ CSGlobalCfg.cfg 线上实测")
    void constantsMatchCppConfig() throws IOException {
        String src = constsSource();
        assertTrue(src.contains("public static final int SS_FUNC_SWITCH_ON = 1;"),
            "switch value SHALL match SS_*_switch=1");
        assertTrue(src.contains("public static final int SS_LOG_REFRESH_TIME_MILLIS = 120000;"),
            "refresh SHALL match SS_log_refshtime=120000");
    }

    private static String sendGameLogSwitchBody() throws IOException {
        String src = fanoutSource();
        int start = src.indexOf("private void sendGameLogSwitch");
        assertTrue(start > 0, "sendGameLogSwitch SHALL exist");
        int end = src.indexOf("\n    }", start);
        assertTrue(end > start, "sendGameLogSwitch body SHALL close");
        return src.substring(start, end);
    }

    private static String constsSource() throws IOException {
        Path module = Paths.get("src/main/java").resolve(CONSTS_REL);
        Path repo = Paths.get("central-server/src/main/java").resolve(CONSTS_REL);
        Path target = Files.exists(module) ? module : repo;
        assertTrue(Files.exists(target), "CsConfigConsts.java SHALL be readable");
        return Files.readString(target);
    }

    private static String fanoutSource() throws IOException {
        Path module = Paths.get("src/main/java").resolve(FANOUT_REL);
        Path repo = Paths.get("central-server/src/main/java").resolve(FANOUT_REL);
        Path target = Files.exists(module) ? module : repo;
        assertTrue(Files.exists(target), "CsCfgFanoutService.java SHALL be readable");
        return Files.readString(target);
    }
}
