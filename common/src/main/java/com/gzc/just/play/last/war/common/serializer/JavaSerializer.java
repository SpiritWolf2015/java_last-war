package com.gzc.just.play.last.war.common.serializer;

import java.io.*;

/**
 * java内置序列化工具类，仅用于调试测试
 */
public final class JavaSerializer {
    private JavaSerializer() {}

    /**
     * 序列化对象为字节数组
     */
    public static byte[] objectToByteArray(Serializable obj) throws IOException {
        if (null == obj) {
            return null;
        }

        try (ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            try (ObjectOutputStream oos = new ObjectOutputStream(bos)) {
                oos.writeObject(obj);
                oos.flush();
                return bos.toByteArray();
            }
        }
    }

    /**
     * 反序列化字节数组为对象
     */
    public static Object byteArrayToObject(byte[] bytes) throws IOException, ClassNotFoundException {
        if (null == bytes) {
            return null;
        }

        try (ByteArrayInputStream bis = new ByteArrayInputStream(bytes)) {
            try (ObjectInputStream ois = new ObjectInputStream(bis)) {
                return ois.readObject();
            }
        }
    }

}
