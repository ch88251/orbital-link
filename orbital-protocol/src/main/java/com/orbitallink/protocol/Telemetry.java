package com.orbitallink.protocol;

public record Telemetry (
  double latitude,
  double longitude,
  double altitude,
  double velocity,
  double temperature,
  double batteryVoltage
) {
  public static final int SIZE = 48;
}

