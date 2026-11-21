package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.function.LongConsumer;

/**
 * 空的 LongConsumer 占位实现，替代 no-op lambda，符合 JVM 热更一文件一主体规范。
 */
public class NoopLongConsumer implements LongConsumer {

    @Override
    public void accept(long value) {
        // 占位实现：委托绑定前不做任何节拍推进
    }
}
