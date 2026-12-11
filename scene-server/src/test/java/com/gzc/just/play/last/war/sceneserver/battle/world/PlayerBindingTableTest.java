package com.gzc.just.play.last.war.sceneserver.battle.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 玩家绑定表骨架行为锁（批 3：具名更新入口与只读视图）。
 */
@DisplayName("玩家绑定表：具名绑定 / 注销 / 只读视图")
class PlayerBindingTableTest {

    @Test
    @DisplayName("具名绑定 SHALL 按主键可读且覆盖旧值")
    void bindIsKeyedByPlayerGuid() {
        PlayerBindingTable table = new PlayerBindingTable();
        table.bind(11L, 101L);
        assertEquals(101L, table.find(11L));
        table.bind(11L, 102L);
        assertEquals(102L, table.find(11L));
        table.bind(0L, 999L);
        assertNull(table.find(0L), "非法主键 SHALL NOT 登记");
    }

    @Test
    @DisplayName("注销与清空 SHALL 只影响本表")
    void unbindAndClearAreScoped() {
        PlayerBindingTable table = new PlayerBindingTable();
        table.bind(21L, 201L);
        table.bind(22L, 202L);
        assertEquals(201L, table.unbind(21L));
        assertNull(table.find(21L));
        assertEquals(202L, table.find(22L));
        table.clear();
        assertNull(table.find(22L));
        assertTrue(table.allOf().isEmpty());
    }

    @Test
    @DisplayName("全量视图 SHALL 只读")
    void allOfIsReadOnly() {
        PlayerBindingTable table = new PlayerBindingTable();
        table.bind(31L, 301L);
        assertThrows(UnsupportedOperationException.class,
            () -> table.allOf().put(32L, 302L), "全量视图 SHALL NOT 可写");
    }
}
