package com.gzc.just.play.last.war.common.handler;

/** 虚拟线程服务器框架的服务器类型，带注册用短码与展示名。 */
public enum FrameworkServerType {
    GATE_SERVER("gate", "GateServer"), LOGIN_SERVER("login", "LoginServer"), BALANCE_SERVER("balance",
        "BalanceServer"), CENTRAL_SERVER("central",
            "CentralServer"), SCENE_SERVER("scene", "SceneServer"), ROBOT_CLIENT("robot-client", "RobotClient");

    private final String code;

    private final String name;

    FrameworkServerType(String code, String name) {
        this.code = code;
        this.name = name;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }
}
