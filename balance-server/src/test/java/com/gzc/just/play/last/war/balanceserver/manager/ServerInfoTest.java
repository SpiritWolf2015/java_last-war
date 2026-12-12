package com.gzc.just.play.last.war.balanceserver.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** 服务器视图值对象的定向单测（场景 B1.1）。 */
class ServerInfoTest {

    /** 构造后只读字段与初始心跳时间。 */
    @Test
    void shouldExposeImmutableFields() {
        ServerInfo info = new ServerInfo(7L, "scene-server@h:50001", "scene", "h", 50001, 10, 200,
            "running", 1234L);

        assertEquals(7L, info.getServerId());
        assertEquals("scene-server@h:50001", info.getServerName());
        assertEquals("scene", info.getServerType());
        assertEquals("h", info.getHost());
        assertEquals(50001, info.getPort());
        assertEquals(10, info.getCurrentLoad());
        assertEquals(200, info.getMaxLoad());
        assertEquals("running", info.getStatus());
        assertEquals(1234L, info.getRegisterTime());
        assertEquals(1234L, info.getLastHeartbeatTime());
    }

    /** 可变字段由 setter 更新。 */
    @Test
    void shouldUpdateMutableFields() {
        ServerInfo info = new ServerInfo(1L, "name", "scene", "h", 50001, 0, 100, "running", 1000L);

        info.setCurrentLoad(40);
        info.setStatus("offline");
        info.setLastHeartbeatTime(2050L);

        assertEquals(40, info.getCurrentLoad());
        assertEquals("offline", info.getStatus());
        assertEquals(2050L, info.getLastHeartbeatTime());
    }

    /** 负载百分比按 maxLoad 计算，maxLoad 非正时返回 0。 */
    @Test
    void shouldComputeLoadPercentage() {
        ServerInfo info = new ServerInfo(1L, "name", "scene", "h", 50001, 25, 100, "running", 1000L);
        assertEquals(25.0, info.getLoadPercentage(), 0.0001);

        info.setCurrentLoad(150);
        assertEquals(150.0, info.getLoadPercentage(), 0.0001);

        ServerInfo zeroMax = new ServerInfo(2L, "name", "scene", "h", 50001, 25, 0, "running", 1000L);
        assertEquals(0.0, zeroMax.getLoadPercentage(), 0.0001);
    }
}
