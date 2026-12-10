package com.gzc.just.play.last.war.sceneserver.battle.world;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 只读视图边界锁（R2S1 / R2S2）。
 */
@DisplayName("只读视图：能力域收窄且无写入能力（R2S1 / R2S2）")
class UnitVitalsViewTest {

    @Test
    @DisplayName("R2S1 单个视图 SHALL NOT 扩展成万能接口")
    void noGodView_R2S1() {
        Method[] methods = UnitVitalsView.class.getDeclaredMethods();
        assertTrue(methods.length <= 15, "R2S1 视图方法数 SHALL 不超过 15");
        assertTrue(methods.length > 0, "R2S1 视图 SHALL 暴露内聚字段读取能力");
    }

    @Test
    @DisplayName("R2S2 视图 SHALL NOT 暴露状态写入方法")
    void viewHasNoSetter_R2S2() {
        for (Method method : UnitVitalsView.class.getDeclaredMethods()) {
            assertFalse(method.getName().startsWith("set"),
                "R2S2 视图 SHALL NOT 暴露 " + method.getName());
        }
    }
}
