---
status: current
owner: lastwar-docs
token: docs
updated: 2026-11-28
---

# 使用 Proto 协议枚举值替换 MessageConstants 常量

## 问题分析

在之前的代码中，我们使用了 `MessageConstants` 类来存储消息ID常量。这种方式存在以下问题：

1. **维护成本高**：需要手动维护两套消息ID定义（proto 文件和 Java 常量类）。
2. **容易出错**：当 proto 文件更新时，可能会忘记同步更新 `MessageConstants` 类。
3. **不一致性风险**：如果 proto 文件和常量类不同步，会导致消息ID不匹配。

## 解决方案

为了解决这些问题，我们使用 Proto 协议文件生成的枚举值直接替换 `MessageConstants` 类的常量。

### 1. 消息枚举结构

- 在 `GCToCS` 类中，消息ID定义在 `MsgNum` 枚举中。
- 在 `GSToGC` 类中，消息ID定义在 `MsgID` 枚举中。

### 2. 更改内容

#### 反序列化器类

将所有反序列化器类的注解从：

```java
@MessageDeserializer(
    messageId = MessageConstants.CG_USER_LOGIN,
    messageType = GCToCS.Login.class,
    module = "gate-server"
)
```

更改为：

```java
@MessageDeserializer(
    messageId = GCToCS.MsgNum.eMsgToGSToCSFromGC_AskLogin_VALUE,
    messageType = GCToCS.Login.class,
    module = "gate-server"
)
```

#### 工厂类

将工厂类中的注册代码从：

```java
MessageDeserializerRegistry.register("gate-server", MessageConstants.CG_USER_LOGIN, new LoginMessageDeserializer());
```

更改为：

```java
MessageDeserializerRegistry.register("gate-server", GCToCS.MsgNum.eMsgToGSToCSFromGC_AskLogin_VALUE, new LoginMessageDeserializer());
```

#### 消息处理器类

将消息处理器类中的常量定义从：

```java
private static final int LOGIN_MESSAGE_ID = MessageConstants.CG_USER_LOGIN;
```

更改为：

```java
private static final int LOGIN_MESSAGE_ID = GCToCS.MsgNum.eMsgToGSToCSFromGC_AskLogin_VALUE;
```

## 优势

1. **单一数据源**：消息ID只定义在 proto 文件中，避免了重复定义。
2. **自动同步**：当 proto 文件更新时，生成的 Java 类会自动更新，无需手动修改。
3. **类型安全**：使用枚举值而不是数字，减少了类型错误的可能性。
4. **易于维护**：只需维护 proto 文件，减少了维护工作量和出错概率。
5. **编译时检查**：如果消息ID不存在，会在编译时报错，而不是运行时。

## 使用示例

### 添加新的消息反序列化器

1. 创建新的反序列化器类：

```java
@MessageDeserializer(
    messageId = GCToCS.MsgNum.eMsgToGSToCSFromGC_CustomMessage_VALUE,
    messageType = CustomMessage.class,
    module = "gate-server"
)
public class CustomMessageDeserializer implements MessageDeserializer {
    @Override
    public Object deserialize(byte[] bytes) {
        try {
            return CustomMessage.parseFrom(bytes);
        } catch (Exception e) {
            logger.error("Failed to parse CustomMessage", e);
            return null;
        }
    }
}
```

2. 在工厂类中注册：

```java
MessageDeserializerRegistry.register("gate-server", 
    GCToCS.MsgNum.eMsgToGSToCSFromGC_CustomMessage_VALUE, 
    new CustomMessageDeserializer());
```

### 使用消息ID

```java
// 从处理器中获取消息ID
public int getMessageId() {
    return GCToCS.MsgNum.eMsgToGSToCSFromGC_AskLogin_VALUE;
}

// 在处理消息时
if (messageId == GCToCS.MsgNum.eMsgToGSToCSFromGC_AskLogin_VALUE) {
    // 处理登录消息
}
```

## 注意事项

1. **枚举名称**：
   - `GCToCS` 中使用 `MsgNum` 枚举
   - `GSToGC` 中使用 `MsgID` 枚举

2. **取值方式**：
   - 使用 `枚举名称_VALUE` 的方式获取数值，例如：
     - `GCToCS.MsgNum.eMsgToGSToCSFromGC_AskLogin_VALUE`
     - `GSToGC.MsgID.eMsgToGCFromGS_GCAskRet_VALUE`

3. **模块一致性**：
   - 确保所有使用相同消息类型的模块使用相同的枚举值。

## 总结

通过这次重构，我们成功地使用 Proto 协议生成的枚举值替换了 `MessageConstants` 类的常量。这种方式更加类型安全、易于维护，并减少了出错的可能性。现在消息ID的定义和实际协议始终保持一致，避免了手动维护常量可能导致的同步问题。