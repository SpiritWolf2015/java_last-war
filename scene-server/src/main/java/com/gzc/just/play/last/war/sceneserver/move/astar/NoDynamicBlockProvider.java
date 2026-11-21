package com.gzc.just.play.last.war.sceneserver.move.astar;

/** NoDynamicBlockProvider：默认无动态阻挡。 */
public class NoDynamicBlockProvider implements DynamicBlockProvider {

    @Override
    public boolean isBlocked(int x, int y) {
        return false;
    }
}
