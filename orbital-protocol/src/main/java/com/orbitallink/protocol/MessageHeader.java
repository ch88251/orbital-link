package com.orbitallink.protocol;

public record MessageHeader(
  int magic,
  short version,
  short messageType,
  int satelliteId,
  long sequenceNumber,
  long timestamp,
  int payloadLength
) {
  public static final int SIZE = 32;
}

