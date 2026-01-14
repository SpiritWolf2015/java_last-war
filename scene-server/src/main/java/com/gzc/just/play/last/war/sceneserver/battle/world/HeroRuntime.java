package com.gzc.just.play.last.war.sceneserver.battle.world;

/**
 * Hero 运行时数据（最小版本：只维护位置与朝向，后续阶段再加血量/技能/BUFF等）。
 */
public class HeroRuntime {
    private final long guid;
    private final int camp;
    private final int heroTypeId;
    private volatile int x;
    private volatile int z;
    private volatile int angle;

    public HeroRuntime(long guid, int camp, int heroTypeId, int x, int z, int angle) {
        this.guid = guid;
        this.camp = camp;
        this.heroTypeId = heroTypeId;
        this.x = x;
        this.z = z;
        this.angle = angle;
    }

    public long getGuid() {
        return guid;
    }

    public int getCamp() {
        return camp;
    }

    public int getHeroTypeId() {
        return heroTypeId;
    }

    public int getX() {
        return x;
    }

    public int getZ() {
        return z;
    }

    public int getAngle() {
        return angle;
    }

    public void setPos(int x, int z, int angle) {
        this.x = x;
        this.z = z;
        this.angle = angle;
    }
}
