package com.gzc.just.play.last.war.common.serializer;

/**
 * Interface for message serialization and deserialization.
 * Provides a unified mechanism for handling message conversions.
 */
public interface MessageSerializer {
    
    /**
     * Serializes a message object to JSON string.
     * 
     * @param message the message object to serialize
     * @return the JSON string representation of the message
     */
    String serialize(Object message);

    /**
     * Serializes a message object to a byte array.
     * 
     * @param message the message object to serialize
     * @return the byte array representation of the message
     */
    default byte[] serializeToBytes(Object message) {
        String json = serialize(message);
        return json != null ? json.getBytes() : null;
    }

}
