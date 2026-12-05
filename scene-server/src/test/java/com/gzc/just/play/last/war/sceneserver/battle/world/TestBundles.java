package com.gzc.just.play.last.war.sceneserver.battle.world;

/**
 * 测试用能力集合工厂：把实现了全部窄接口的能力源展开成 16 个能力域字段。
 */
public final class TestBundles {

    private TestBundles() {
    }

    public static BattleCapabilityBundle from(TestCapabilitySource source) {
        return new BattleCapabilityBundle(source, source, source, source, source,
            source, source, source, source, source, source, source, source, source, source, source);
    }
}
