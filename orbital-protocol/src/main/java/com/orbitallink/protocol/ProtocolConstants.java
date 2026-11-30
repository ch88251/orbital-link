package com.orbitallink.protocol;

public final class ProtocolConstants {

  private ProtocolConstants() {
    throw new AssertionError("Cannot instantiate constants class");
  }

  public static final int MAGIC_NUMBER = 0x4F52424C;
  public static final short VERSION = 1;
  public static final short MESSAGE_TYPE = 1;
  public static final int HEADER_SIZE = 32;
  public static final int PAYLOAD_SIZE = 48;
  public static final int FRAME_SIZE = 80;
  public static final int MAX_SATELLITE_ID = 10000;
}
