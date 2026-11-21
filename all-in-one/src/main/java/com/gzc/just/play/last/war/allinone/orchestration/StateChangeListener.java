package com.gzc.just.play.last.war.allinone.orchestration;

/**
 * 状态变更监听器
 */
public interface StateChangeListener {
    void onStateChange(ServerType serverType, ServerState oldState, ServerState newState);
}
