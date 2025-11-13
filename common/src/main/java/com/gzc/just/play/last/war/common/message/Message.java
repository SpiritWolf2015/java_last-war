package com.gzc.just.play.last.war.common.message;

public class Message {

    private MessageHeader header;

    private byte[] body;

    public Message() {
        this.header = new MessageHeader();
    }

    public MessageHeader getHeader() {
        return header;
    }

    public void setHeader(MessageHeader header) {
        this.header = header;
    }

    public Message(int messageId, byte[] body) {
        this.header = new MessageHeader(messageId, body != null ? body.length : 0);
        this.body = body;
    }

    public Message(int messageId, int sessionId, byte[] body) {
        this.header = new MessageHeader(messageId, body != null ? body.length : 0, sessionId);
        this.body = body;
    }

    public int getMessageId() {
        return header != null ? header.getMessageId() : 0;
    }

    public void setMessageId(int messageId) {
        if (header != null) {
            header.setMessageId(messageId);
        }
    }

    public int getSessionId() {
        return header != null ? header.getSessionId() : 0;
    }

    public void setSessionId(int sessionId) {
        if (header != null) {
            header.setSessionId(sessionId);
        }
    }

    public int getLength() {
        return header != null ? header.getLength() : 0;
    }

    public int getSequence() {
        return header != null ? header.getSequence() : 0;
    }

    public void setSequence(int sequence) {
        if (header != null) {
            header.setSequence(sequence);
        }
    }

    public long getTimestamp() {
        return header != null ? header.getTimestamp() : 0;
    }

    public void setTimestamp(long timestamp) {
        if (header != null) {
            header.setTimestamp(timestamp);
        }
    }

    public int getExt() {
        return header != null ? header.getExt() : 0;
    }

    public void setExt(int ext) {
        if (header != null) {
            header.setExt(ext);
        }
    }

    public void setBody(byte[] body) {
        this.body = body;
        if (header != null) {
            header.setLength(body != null ? body.length : 0);
        }
    }

public void setBody(String body) {
        this.body = body != null ? body.getBytes(java.nio.charset.StandardCharsets.UTF_8) : null;
        if (header != null) {
            header.setLength(this.body != null ? this.body.length : 0);
        }
    }

    public void setBody(Object body) {
        if (body == null) {
            this.body = null;
        } else if (body instanceof byte[]) {
            this.body = (byte[]) body;
        } else if (body instanceof String) {
            this.body = ((String) body).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        } else {
            // For other object types, convert to JSON string
            try {
                com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
                String json = mapper.writeValueAsString(body);
                this.body = json.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            } catch (Exception e) {
                this.body = body.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
            }
        }
        
        if (header != null) {
            header.setLength(this.body != null ? this.body.length : 0);
        }
    }

    public byte[] getBody() {
        return body;
    }
    
    /**
     * Get message body as string.
     * Converts byte array to UTF-8 string.
     * 
     * @return body as string, or null if body is null
     */
    public String getBodyAsString() {
        if (body == null) {
            return null;
        }
        return new String(body, java.nio.charset.StandardCharsets.UTF_8);
    }
}
