package com.orbitallink.protocol;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import java.nio.ByteBuffer;
import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;

class TelemetryCodecTest {

  @Test
  void testEncodeDecodeRoundtrip() {
    Telemetry original = new Telemetry(40.7128, -74.0060, 100.0, 7.5, 25.3, 12.4);
    ByteBuffer buffer = ByteBuffer.allocate(1024);

    TelemetryCodec.encode(original, buffer);

    buffer.flip();
    Telemetry decoded = TelemetryCodec.decode(buffer);

    assertEquals(original.latitude(), decoded.latitude());
    assertEquals(original.longitude(), decoded.longitude());
    assertEquals(original.altitude(), decoded.altitude());
    assertEquals(original.velocity(), decoded.velocity());
    assertEquals(original.temperature(), decoded.temperature());
    assertEquals(original.batteryVoltage(), decoded.batteryVoltage());
  }

  @Test
  void testEncodeDecodeWithZeroValues() {
    Telemetry original = new Telemetry(0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    ByteBuffer buffer = ByteBuffer.allocate(1024);

    TelemetryCodec.encode(original, buffer);
    buffer.flip();
    Telemetry decoded = TelemetryCodec.decode(buffer);

    assertEquals(0.0, decoded.latitude());
    assertEquals(0.0, decoded.longitude());
    assertEquals(0.0, decoded.altitude());
    assertEquals(0.0, decoded.velocity());
    assertEquals(0.0, decoded.temperature());
    assertEquals(0.0, decoded.batteryVoltage());
  }

  @Test
  void testEncodeDecodeWithNegativeValues() {
    Telemetry original = new Telemetry(-45.5, -120.75, -500.25, -15.3, -40.1, -0.5);
    ByteBuffer buffer = ByteBuffer.allocate(1024);

    TelemetryCodec.encode(original, buffer);
    buffer.flip();
    Telemetry decoded = TelemetryCodec.decode(buffer);

    assertEquals(-45.5, decoded.latitude());
    assertEquals(-120.75, decoded.longitude());
    assertEquals(-500.25, decoded.altitude());
    assertEquals(-15.3, decoded.velocity());
    assertEquals(-40.1, decoded.temperature());
    assertEquals(-0.5, decoded.batteryVoltage());
  }

  @Test
  void testEncodeDecodeWithLargeValues() {
    Telemetry original = new Telemetry(89.999, 179.999, 400000.0, 10000.0, 100.0, 48.5);
    ByteBuffer buffer = ByteBuffer.allocate(1024);

    TelemetryCodec.encode(original, buffer);
    buffer.flip();
    Telemetry decoded = TelemetryCodec.decode(buffer);

    assertEquals(89.999, decoded.latitude());
    assertEquals(179.999, decoded.longitude());
    assertEquals(400000.0, decoded.altitude());
    assertEquals(10000.0, decoded.velocity());
    assertEquals(100.0, decoded.temperature());
    assertEquals(48.5, decoded.batteryVoltage());
  }

  @Test
  void testEncodeWithJustBelowMinimumBuffer() {
    Telemetry telemetry = new Telemetry(1.0, 2.0, 3.0, 4.0, 5.0, 6.0);
    ByteBuffer buffer = ByteBuffer.allocate(Telemetry.SIZE - 1);

    assertThrows(BufferOverflowException.class, () -> TelemetryCodec.encode(telemetry, buffer));
    assertEquals(0, buffer.position());
  }

  @Test
  void testDecodeWithJustBelowMinimumBuffer() {
    ByteBuffer buffer = ByteBuffer.allocate(Telemetry.SIZE - 1);

    assertThrows(BufferUnderflowException.class, () -> TelemetryCodec.decode(buffer));
    assertEquals(0, buffer.position());
  }

  @Test
  void testEncodeMovesBufferPosition() {
    Telemetry telemetry = new Telemetry(1.0, 2.0, 3.0, 4.0, 5.0, 6.0);
    ByteBuffer buffer = ByteBuffer.allocate(1024);

    int initialPosition = buffer.position();
    TelemetryCodec.encode(telemetry, buffer);

    assertEquals(initialPosition + Telemetry.SIZE, buffer.position());
  }

  @Test
  void testDecodeMovesBufferPosition() {
    ByteBuffer buffer = ByteBuffer.allocate(1024);
    buffer.putDouble(1.0);
    buffer.putDouble(2.0);
    buffer.putDouble(3.0);
    buffer.putDouble(4.0);
    buffer.putDouble(5.0);
    buffer.putDouble(6.0);
    buffer.flip();

    int initialPosition = buffer.position();
    TelemetryCodec.decode(buffer);

    assertEquals(initialPosition + Telemetry.SIZE, buffer.position());
  }

  @Test
  void testMultipleEncodeDecodeSequence() {

    ByteBuffer buffer = ByteBuffer.allocate(1024);

    Telemetry first = new Telemetry(1.1, 2.2, 3.3, 4.4, 5.5, 6.6);
    Telemetry second = new Telemetry(10.1, 20.2, 30.3, 40.4, 50.5, 60.6);


    TelemetryCodec.encode(first, buffer);
    TelemetryCodec.encode(second, buffer);

    buffer.flip();
    Telemetry decodedFirst = TelemetryCodec.decode(buffer);
    Telemetry decodedSecond = TelemetryCodec.decode(buffer);

    assertEquals(first.latitude(), decodedFirst.latitude());
    assertEquals(second.latitude(), decodedSecond.latitude());
    assertEquals(first.longitude(), decodedFirst.longitude());
    assertEquals(second.longitude(), decodedSecond.longitude());
    assertEquals(first.altitude(), decodedFirst.altitude());
    assertEquals(second.altitude(), decodedSecond.altitude());
    assertEquals(first.velocity(), decodedFirst.velocity());
    assertEquals(second.velocity(), decodedSecond.velocity());
    assertEquals(first.temperature(), decodedFirst.temperature());
    assertEquals(second.temperature(), decodedSecond.temperature());
    assertEquals(first.batteryVoltage(), decodedFirst.batteryVoltage());
    assertEquals(second.batteryVoltage(), decodedSecond.batteryVoltage());
  }

  @Test
  void testEncodeDecodePreservesExtremeValues() {
    Telemetry original = new Telemetry(Double.MAX_VALUE, Double.MIN_VALUE, Double.MIN_NORMAL,
                                       -Double.MAX_VALUE, Math.PI, Math.E);
    ByteBuffer buffer = ByteBuffer.allocate(1024);

    TelemetryCodec.encode(original, buffer);
    buffer.flip();
    Telemetry decoded = TelemetryCodec.decode(buffer);

    assertEquals(original.latitude(), decoded.latitude());
    assertEquals(original.longitude(), decoded.longitude());
    assertEquals(original.altitude(), decoded.altitude());
    assertEquals(original.velocity(), decoded.velocity());
    assertEquals(original.temperature(), decoded.temperature());
    assertEquals(original.batteryVoltage(), decoded.batteryVoltage());
  }

  @Test
  void testEncodeWithExactly48ByteBuffer() {
    Telemetry telemetry = new Telemetry(1.0, 2.0, 3.0, 4.0, 5.0, 6.0);
    ByteBuffer buffer = ByteBuffer.allocate(Telemetry.SIZE);

    TelemetryCodec.encode(telemetry, buffer);
    assertEquals(Telemetry.SIZE, buffer.position());
  }

  @Test
  void testDecodeWithExactly48ByteBuffer() {
    Telemetry telemetry = new Telemetry(1.0, 2.0, 3.0, 4.0, 5.0, 6.0);
    ByteBuffer buffer = ByteBuffer.allocate(Telemetry.SIZE);

    TelemetryCodec.encode(telemetry, buffer);
    buffer.flip();
    Telemetry decoded = TelemetryCodec.decode(buffer);

    assertEquals(telemetry.latitude(), decoded.latitude());
    assertEquals(telemetry.longitude(), decoded.longitude());
    assertEquals(telemetry.altitude(), decoded.altitude());
    assertEquals(telemetry.velocity(), decoded.velocity());
    assertEquals(telemetry.temperature(), decoded.temperature());
    assertEquals(telemetry.batteryVoltage(), decoded.batteryVoltage());
  }

  @Test
  void testOffsetPinning() {
    ByteBuffer buffer = ByteBuffer.allocate(48);
    buffer.putDouble(0, 1.0);
    buffer.putDouble(8, 2.0);
    buffer.putDouble(16, 3.0);
    buffer.putDouble(24, 4.0);
    buffer.putDouble(32, 5.0);
    buffer.putDouble(40, 6.0);
    buffer.limit(48);

    Telemetry decoded = TelemetryCodec.decode(buffer);
    assertEquals(1.0, decoded.latitude());
    assertEquals(2.0, decoded.longitude());
    assertEquals(3.0, decoded.altitude());
    assertEquals(4.0, decoded.velocity());
    assertEquals(5.0, decoded.temperature());
    assertEquals(6.0, decoded.batteryVoltage());
  }
}
