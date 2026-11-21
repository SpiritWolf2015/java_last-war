package com.gzc.just.play.last.war.common.serializer;

/** 反序列化选项配置。 */
public class DeserializeOptions {

    private boolean compressionEnabled = false;

    private boolean encryptionEnabled = false;

    private String compressionType = "gzip";

    private String encryptionType = "none";

    private byte[] encryptionKey = null;

    public static DeserializeOptions defaults() {
        return new DeserializeOptions();
    }

    public DeserializeOptions withCompression(boolean enabled) {
        this.compressionEnabled = enabled;
        return this;
    }

    public DeserializeOptions withCompression(String type) {
        this.compressionEnabled = true;
        this.compressionType = type;
        return this;
    }

    public DeserializeOptions withEncryption(boolean enabled) {
        this.encryptionEnabled = enabled;
        return this;
    }

    public DeserializeOptions withEncryption(String type, byte[] key) {
        this.encryptionEnabled = true;
        this.encryptionType = type;
        this.encryptionKey = key;
        return this;
    }

    public boolean isCompressionEnabled() {
        return compressionEnabled;
    }

    public boolean isEncryptionEnabled() {
        return encryptionEnabled;
    }

    public String getCompressionType() {
        return compressionType;
    }

    public String getEncryptionType() {
        return encryptionType;
    }

    public byte[] getEncryptionKey() {
        return encryptionKey;
    }
}
