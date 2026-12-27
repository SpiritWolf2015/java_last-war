package com.gzc.just.play.last.war.allinone.orchestration;

import java.util.HashMap;
import java.util.Map;
import javax.inject.Inject;
import javax.inject.Singleton;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;

/**
 * 服务器状态管理器
 * 跟踪服务器启动状态和端口监听状态
 */
@Singleton
public class ServerStateManager implements ProcessService {

    /** 由图构造的默认实例。 */
    @Inject
    public ServerStateManager() {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(ServerStateManager.class);

    /** 运行态由唯一 owner 线程独占，SHALL NOT 回添并发容器。 */
    private final Map<ServerType, ServerState> serverStates = new HashMap<>();

    /** 运行态由唯一 owner 线程独占，SHALL NOT 回添并发容器。 */
    private final Map<ServerType, Object> serverBeans = new HashMap<>();

    /** 运行态由唯一 owner 线程独占，SHALL NOT 回添并发容器。 */
    private final Map<ServerType, Long> stateChangeTimestamps = new HashMap<>();

    private StateChangeListener stateChangeListener;

    /** 初始化状态管理器，由装配入口显式调用。 */
    public void initialize() {
        LOGGER.info("Initializing server state manager...");

        // 初始化所有服务器状态为UNINITIALIZED
        for (ServerType serverType : ServerType.values()) {
            serverStates.put(serverType, ServerState.UNINITIALIZED);
            stateChangeTimestamps.put(serverType, System.currentTimeMillis());
        }

        LOGGER.info("Server state manager initialized with {} servers", ServerType.values().length);
    }

    /**
     * 显式注册服务器实例（替代容器按名反查）。
     *
     * @param serverType 服务器类型
     * @param bean 服务器实例
     */
    public void registerServerBean(ServerType serverType, Object bean) {
        if (bean != null) {
            serverBeans.put(serverType, bean);
        }
    }

    /**
     * 设置状态变更监听器
     * @param listener 监听器
     */
    public void setStateChangeListener(StateChangeListener listener) {
        this.stateChangeListener = listener;
    }

    /**
     * 获取服务器状态
     * @param serverType 服务器类型
     * @return 当前状态
     */
    public ServerState getServerState(ServerType serverType) {
        return serverStates.get(serverType);
    }

    /**
     * 获取所有服务器状态
     * @return 服务器状态映射
     */
    public Map<String, ServerState> getAllServerStates() {
        Map<String, ServerState> result = new HashMap<>();
        for (Map.Entry<ServerType, ServerState> entry : serverStates.entrySet()) {
            result.put(entry.getKey().getName(), entry.getValue());
        }
        return result;
    }

    /**
     * 更新服务器状态
     * @param serverType 服务器类型
     * @param newState 新状态
     * @return 是否成功更新
     */
    public boolean updateServerState(ServerType serverType, ServerState newState) {
        ServerState oldState = serverStates.get(serverType);

        if (oldState == newState) {
            return true;
        }

        // 验证状态转换是否合法
        if (!isValidStateTransition(oldState, newState)) {
            LOGGER.warn("Invalid state transition for {}: {} -> {}",
                serverType.getName(), oldState, newState);
            return false;
        }

        serverStates.put(serverType, newState);
        stateChangeTimestamps.put(serverType, System.currentTimeMillis());

        LOGGER.info("Updated server state: {} {} -> {}",
            serverType.getName(), oldState, newState);

        // 通知监听器
        if (stateChangeListener != null) {
            try {
                stateChangeListener.onStateChange(serverType, oldState, newState);
            } catch (Exception e) {
                LOGGER.error("Error in state change listener", e);
            }
        }

        return true;
    }

    /**
     * 检查状态转换是否合法
     * @param oldState 旧状态
     * @param newState 新状态
     * @return 是否合法
     */
    private boolean isValidStateTransition(ServerState oldState, ServerState newState) {
        // 错误状态可以转换到任何状态
        if (oldState == ServerState.ERROR) {
            return true;
        }

        if (oldState == ServerState.UNINITIALIZED) {
            return newState == ServerState.INITIALIZING;
        }
        if (oldState == ServerState.INITIALIZING) {
            return newState == ServerState.INITIALIZED || newState == ServerState.ERROR;
        }
        if (oldState == ServerState.INITIALIZED) {
            return newState == ServerState.STARTING;
        }
        if (oldState == ServerState.STARTING) {
            return newState == ServerState.LISTENING || newState == ServerState.ERROR;
        }
        if (oldState == ServerState.LISTENING) {
            return newState == ServerState.CONNECTING || newState == ServerState.ERROR;
        }
        if (oldState == ServerState.CONNECTING) {
            return newState == ServerState.CONNECTED || newState == ServerState.ERROR;
        }
        if (oldState == ServerState.CONNECTED) {
            return newState == ServerState.READY || newState == ServerState.ERROR;
        }
        if (oldState == ServerState.READY) {
            return newState == ServerState.RUNNING || newState == ServerState.ERROR;
        }
        if (oldState == ServerState.RUNNING) {
            return newState == ServerState.STOPPING;
        }
        if (oldState == ServerState.STOPPING) {
            return newState == ServerState.STOPPED;
        }
        if (oldState == ServerState.STOPPED) {
            return true; // 可以重新启动
        }
        if (oldState == ServerState.UNHEALTHY) {
            return newState == ServerState.RUNNING || newState == ServerState.ERROR;
        }
        return false;
    }

    /**
     * 获取服务器Bean
     * @param serverType 服务器类型
     * @return 服务器Bean实例
     */
    public Object getServerBean(ServerType serverType) {
        return serverBeans.get(serverType);
    }

    /**
     * 检查服务器是否准备就绪
     * @param serverType 服务器类型
     * @return 是否准备就绪
     */
    public boolean isServerReady(ServerType serverType) {
        ServerState state = serverStates.get(serverType);
        return state == ServerState.READY || state == ServerState.RUNNING;
    }

    /**
     * 检查服务器是否正在运行
     * @param serverType 服务器类型
     * @return 是否正在运行
     */
    public boolean isServerRunning(ServerType serverType) {
        ServerState state = serverStates.get(serverType);
        return state == ServerState.RUNNING ||
            state == ServerState.CONNECTED ||
            state == ServerState.READY;
    }

    /**
     * 检查服务器是否发生错误
     * @param serverType 服务器类型
     * @return 是否发生错误
     */
    public boolean isServerError(ServerType serverType) {
        ServerState state = serverStates.get(serverType);
        return state == ServerState.ERROR || state == ServerState.UNHEALTHY;
    }

    /**
     * 停止所有服务器
     */
    public void stopAllServers() {
        LOGGER.info("Stopping all servers...");

        for (ServerType serverType : ServerType.values()) {
            if (isServerRunning(serverType)) {
                updateServerState(serverType, ServerState.STOPPING);
            }
        }

        // 这里应该调用实际的服务器停止逻辑
        // 例如，通过反射调用服务器Bean的停止方法
    }

    /**
     * 获取状态变更时间戳
     * @param serverType 服务器类型
     * @return 时间戳
     */
    public long getStateChangeTimestamp(ServerType serverType) {
        return stateChangeTimestamps.get(serverType);
    }

    /**
     * 获取状态持续时间
     * @param serverType 服务器类型
     * @return 持续时间（毫秒）
     */
    public long getStateDuration(ServerType serverType) {
        Long timestamp = stateChangeTimestamps.get(serverType);
        return timestamp != null ? System.currentTimeMillis() - timestamp : 0;
    }
}
