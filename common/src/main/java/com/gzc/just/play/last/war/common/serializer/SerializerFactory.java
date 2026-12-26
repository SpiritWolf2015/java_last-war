package com.gzc.just.play.last.war.common.serializer;

/**
 * 序列化器工厂类
 * 统一管理项目中使用的序列化方式
 *
 * <p>构造期一次性发布不可变实例：原 DCL 依赖 volatile 与 synchronized 做安全发布，
 * 但 {@code setSerializerType} / {@code resetSerializers} 全库零调用点（切换能力未接线），
 * 且实例本身无状态。按 change {@code converge-framework-thread-model} 的 D2 单 owner 论证，
 * 改为类初始化期一次性构造，SHALL NOT 回添手写单例的 DCL 形态。
 */
public class SerializerFactory {

    /** 默认使用 Protobuf 序列化，运行期不切换。 */
    private static final SerializerType CURRENT_SERIALIZER_TYPE = SerializerType.PROTOBUF;

    /** 无状态序列化器实例：由 JVM 类初始化安全发布，不需要 volatile / 双重检查锁定。 */
    private static final MessageSerializer PROTOBUF_SERIALIZER = new ProtobufMessageSerializer();

    private SerializerFactory() {
    }

    /**
     * 获取当前使用的序列化类型
     * @return 当前序列化类型
     */
    public static SerializerType getCurrentSerializerType() {
        return CURRENT_SERIALIZER_TYPE;
    }

    /**
     * 获取当前配置的序列化器实例
     * @return 序列化器实例
     */
    public static MessageSerializer getSerializer() {
        return PROTOBUF_SERIALIZER;
    }

    /**
     * 获取当前序列化器的名称
     * @return 序列化器名称
     */
    public static String getSerializerName() {
        if (CURRENT_SERIALIZER_TYPE == SerializerType.PROTOBUF) {
            return "Protobuf";
        }
        return "Unknown";
    }
}
