package com.orbitallink.protocol;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public final class MessageHeaderCodec {

  private MessageHeaderCodec() {}

  public static void encode(MessageHeader messageHeader, ByteBuffer buffer) throws ProtocolException {

    if (buffer.remaining() < MessageHeader.SIZE) {
      throw new ProtocolException("buffer overflow");
    }

    buffer.order(ByteOrder.BIG_ENDIAN);
    
    buffer.putInt(messageHeader.magic());
    buffer.putShort(messageHeader.version());
    buffer.putShort(messageHeader.messageType());
    buffer.putInt(messageHeader.satelliteId());
    buffer.putLong(messageHeader.sequenceNumber());
    buffer.putLong(messageHeader.timestamp());
    buffer.putInt(messageHeader.payloadLength());
  }

  public static MessageHeader decode(ByteBuffer buffer) throws ProtocolException {

    if (buffer.remaining() < MessageHeader.SIZE) {
      throw new ProtocolException("buffer underflow");
    }

    buffer.order(ByteOrder.BIG_ENDIAN);

    int magic = buffer.getInt();
    if (magic != ProtocolConstants.MAGIC_NUMBER) {
      throw new ProtocolException(String.format("bad magic: 0x%08X", magic));
    }

    short version = buffer.getShort();
    if (version != ProtocolConstants.VERSION) {
      throw new ProtocolException(String.format("bad version: %d", version));
    }

    short messageType = buffer.getShort();
    if (messageType != ProtocolConstants.MESSAGE_TYPE) {
      throw new ProtocolException(String.format("bad message type: %d", messageType));
    }

    int satelliteId = buffer.getInt();
    if (satelliteId <= 0 || satelliteId > ProtocolConstants.MAX_SATELLITE_ID) {
      throw new ProtocolException(String.format("bad satellite ID: %d", satelliteId));
    }

    long sequenceNumber = buffer.getLong();
    if (sequenceNumber < 0) {
      throw new ProtocolException(String.format("bad sequence number: %d", sequenceNumber));
    }

    long timestamp = buffer.getLong();
    if (timestamp < 0) {
      throw new ProtocolException(String.format("bad timestamp: %d", timestamp));
    }

    int payloadLength = buffer.getInt();
    if (payloadLength != ProtocolConstants.PAYLOAD_SIZE) {
      throw new ProtocolException(String.format("bad payload length: %d", payloadLength));
    }
        
    return new MessageHeader(
        magic,
        version,
        messageType,
        satelliteId,
        sequenceNumber,
        timestamp,
        payloadLength);
  }
}
