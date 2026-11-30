package com.orbitallink.protocol;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.BufferOverflowException;


public final class TelemetryCodec {

  private TelemetryCodec() {}

  public static void encode(Telemetry telemetry, ByteBuffer buffer) {

    if (buffer.remaining() < MessageHeader.SIZE) {
      throw new BufferOverflowException();
    }

    buffer.order(ByteOrder.BIG_ENDIAN);

    buffer.putDouble(telemetry.latitude());
    buffer.putDouble(telemetry.longitude());
    buffer.putDouble(telemetry.altitude());
    buffer.putDouble(telemetry.velocity());
    buffer.putDouble(telemetry.temperature());
    buffer.putDouble(telemetry.batteryVoltage());
  }

  public static Telemetry decode(ByteBuffer buffer) {

    if (buffer.remaining() < MessageHeader.SIZE) {
      throw new BufferOverflowException();
    }

    buffer.order(ByteOrder.BIG_ENDIAN);

    return new Telemetry(
        buffer.getDouble(),
        buffer.getDouble(),
        buffer.getDouble(),
        buffer.getDouble(),
        buffer.getDouble(),
        buffer.getDouble());
  }
}
