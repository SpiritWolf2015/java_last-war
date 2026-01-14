package com.gzc.just.play.last.war.sceneserver.battle.util;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;

public final class BattleMath {

    private BattleMath() {
    }

    public static int calcAngleDeg(Vector3 dir) {
        if (dir == null) {
            return 0;
        }
        double dx = dir.getX();
        double dz = dir.getZ();
        if (Math.abs(dx) < 1e-6 && Math.abs(dz) < 1e-6) {
            return 0;
        }

        double deg = Math.toDegrees(Math.atan2(dz, dx));
        int angle = (int) Math.round(deg);
        angle %= 360;
        if (angle < 0) {
            angle += 360;
        }
        return angle;
    }
}
