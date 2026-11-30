# OrbitalLink — Project Planning

## 1. Project overview

OrbitalLink is a fictional satellite telemetry processing system designed to provide practical experience with high-performance I/O in Java 21. Simulated satellites continuously transmit binary telemetry messages over TCP to a ground station, which receives, validates, processes, and eventually stores and redistributes the data.

The primary objective is education: understand how Java networking, buffer management, concurrency, and operating-system I/O capabilities work, then measure the trade-offs between alternative implementations.

All satellite data and protocols are synthetic. This project is not intended to implement an operational satellite control system or any proprietary protocol.

### Goals

- Design and implement a custom binary wire protocol.
- Understand TCP framing, partial reads and writes, and connection lifecycle management.
- Practice scattering reads, gathering writes, direct buffers, buffer slicing, and buffer reuse.
- Compare blocking I/O, virtual threads, non-blocking selectors, and asynchronous channels.
- Implement bounded processing queues and backpressure.
- Explore high-performance file I/O and telemetry replay.
- Measure throughput, latency, CPU utilization, allocations, and memory consumption.
- Use Java Flight Recorder (JFR), Java Mission Control (JMC), and JMH to investigate performance.
- Develop incrementally with automated tests and reproducible experiments.

### Initial constraints and non-goals

- Java 21 is the required runtime and compilation target.
- Gradle multi-module build; JUnit 5 for automated tests.
- Standard Java APIs for the initial runtime implementation.
- No Spring Boot, WebLogic, IBM MQ, Netty, database, or GUI in the initial implementation.
- No Java object serialization, JSON, or XML on the telemetry wire.
- No production performance guarantees; all targets are experimental.
- No real satellite communication, command/control, or operational data.

## 2. Technology stack

| Category | Technology |
| --- | --- |
| Language | Java 21 |
| Build | Gradle, Java toolchains |
| Networking | Java NIO / TCP |
| Concurrency | Platform threads, virtual threads, selectors, asynchronous channels |
| Protocol | Custom binary protocol, big-endian byte order |
| Unit and integration testing | JUnit 5 |
| Microbenchmarking | JMH |
| Profiling | Java Flight Recorder, Java Mission Control |
| Storage | FileChannel, MappedByteBuffer |
| Architecture diagrams | PlantUML or Mermaid |
| Optional monitoring GUI | JavaFX |

## 3. System architecture

```mermaid
flowchart TD
    S1[Satellite simulator 1] -->|TCP / binary| GS
    S2[Satellite simulator 2] -->|TCP / binary| GS
    SN[Satellite simulator N] -->|TCP / binary| GS
    subgraph GS[Ground station server]
        A[ServerSocketChannel] --> B[Connection handlers]
        B --> C[Scatter / gather I/O]
        C --> D[Binary protocol decoder]
    end
    GS --> E[Telemetry processing engine]
    E --> F[Binary storage]
    E --> G[Monitoring client]
    E --> H[Performance metrics]
```

The diagram describes the intended architecture, not a requirement to implement all components immediately. Connection handlers will initially use blocking I/O and later support alternative implementations.

### Components

| Component | Responsibility |
| --- | --- |
| Satellite simulator | Generate synthetic telemetry at configurable rates; maintain TCP connections and transmit frames. |
| Ground station server | Accept connections, receive complete frames, validate and decode them, and handle disconnects. |
| Telemetry processing engine | Validate domain values, track sequence numbers, route telemetry, and apply backpressure. |
| Binary storage | Persist validated frames and support playback or archive export. |
| Monitoring client | Display or subscribe to telemetry and operational metrics; optional later phase. |
| Benchmark/load generator | Produce reproducible workloads and collect comparable performance results. |

## 4. Binary communication protocol

### 4.1 Version 1 frame format

Version 1 uses fixed-length telemetry frames to simplify the first implementation and provide a natural use case for scattering reads and gathering writes.

```text
  0                         32                              80
  +-------------------------+-------------------------------+
  | Header (32 bytes)       | Telemetry payload (48 bytes)  |
  +-------------------------+-------------------------------+
                      Total: 80 bytes
```

All multibyte values use big-endian byte order (`ByteOrder.BIG_ENDIAN`). Java `double` values are encoded as IEEE 754 binary64 values. TCP does not preserve application message boundaries; frame boundaries must be reconstructed by the receiver.

### 4.2 Header — 32 bytes

| Offset | Field | Java type | Size | Meaning |
| ---: | --- | --- | ---: | --- |
| 0 | Magic number | `int` | 4 | Identifies OrbitalLink frames |
| 4 | Protocol version | `short` | 2 | Wire format version |
| 6 | Message type | `short` | 2 | Identifies payload type |
| 8 | Satellite ID | `int` | 4 | Synthetic source identifier |
| 12 | Sequence number | `long` | 8 | Increasing number per satellite/session |
| 20 | Timestamp | `long` | 8 | Generation time |
| 28 | Payload length | `int` | 4 | Payload size in bytes |
| | **Total** | | **32** | |

Proposed initial conventions (design defaults to confirm during implementation):

- Magic: `0x4F52424C` (ASCII `ORBL`).
- Version: `1`.
- Message type: `1` for telemetry.
- Satellite IDs: positive integers.
- Sequence number: nonnegative, starting at zero for each simulator session; reconnect/reset semantics must be documented before enforcing cross-session ordering.
- Timestamp: Unix epoch milliseconds in UTC.
- Payload length: exactly 48 for version 1 telemetry.
- Invalid magic, unsupported version/type, or invalid length: reject the frame and close the connection in the initial implementation.

Example Java record:

```java
public record MessageHeader(
    int magic,
    short version,
    short messageType,
    int satelliteId,
    long sequenceNumber,
    long timestamp,
    int payloadLength
) {}
```

### 4.3 Telemetry payload — 48 bytes

Offsets below are relative to the beginning of the payload.

| Offset | Field | Java type | Size | Proposed units |
| ---: | --- | --- | ---: | --- |
| 0 | Latitude | `double` | 8 | Degrees |
| 8 | Longitude | `double` | 8 | Degrees |
| 16 | Altitude | `double` | 8 | Kilometers |
| 24 | Velocity | `double` | 8 | Kilometers/second |
| 32 | Temperature | `double` | 8 | Degrees Celsius |
| 40 | Battery voltage | `double` | 8 | Volts |
| | **Total** | | **48** | |

```java
public record Telemetry(
    double latitude,
    double longitude,
    double altitude,
    double velocity,
    double temperature,
    double batteryVoltage
) {}
```

Example encoder (caller supplies a writable buffer with at least 48 bytes remaining, starting at position zero for this example):

```java
public void encode(Telemetry telemetry, ByteBuffer buffer) {
    buffer.order(ByteOrder.BIG_ENDIAN);
    buffer.putDouble(telemetry.latitude());
    buffer.putDouble(telemetry.longitude());
    buffer.putDouble(telemetry.altitude());
    buffer.putDouble(telemetry.velocity());
    buffer.putDouble(telemetry.temperature());
    buffer.putDouble(telemetry.batteryVoltage());
    buffer.flip();
}
```

### 4.4 Future protocol evolution

Once fixed-size frames are working, introduce variable-length payloads and additional message types (e.g., simulated health/status messages and optional acknowledgments). Read and validate the header before allocating or reading an unknown-length payload. Enforce an explicit maximum frame size and reject negative or oversized lengths. Do not trust a length supplied by a remote client.

## 5. Java 21 I/O and concurrency features

| Java feature | Application in OrbitalLink |
| --- | --- |
| `SocketChannel` | TCP client and server-side connections |
| `ServerSocketChannel` | Accept incoming connections |
| `ScatteringByteChannel` | Read fixed-size headers and payloads into separate buffers |
| `GatheringByteChannel` | Send headers and payloads without concatenating them |
| `ByteBuffer` | Binary encoding, decoding, position/limit/capacity management |
| `ByteOrder` | Explicit network byte order |
| `ByteBuffer.allocateDirect()` | Explore reduced intermediate native I/O copying |
| `ByteBuffer.slice()` | Shared-memory views without copying bytes |
| `FileChannel` | Persistent binary telemetry archives |
| `MappedByteBuffer` | Memory-mapped archive reads and writes |
| `FileChannel.transferTo()` | Efficient archive export or transfer |
| `Selector` | Multiplex non-blocking channels |
| `AsynchronousSocketChannel` | Completion-based asynchronous network I/O |
| Virtual threads | Scalable blocking connection handling |
| `AtomicLong` | Exact atomic counters / sequence generation |
| `LongAdder` | High-contention aggregate metrics |
| `BlockingQueue` | Bounded handoff between I/O and processing |
| JFR | Runtime profiling and diagnostics |
| JMH | Isolated codec and buffer-operation microbenchmarks |

### 5.1 Scattering reads

For version 1, both buffer sizes are known in advance. A blocking `SocketChannel` can fill both buffers using the scattering API. The following illustrative method assumes writable, empty buffers sized exactly 32 and 48 bytes respectively:

```java
static void readFrame(SocketChannel channel, ByteBuffer header,
                      ByteBuffer payload) throws IOException {
    ByteBuffer[] buffers = {header, payload};
    while (header.hasRemaining() || payload.hasRemaining()) {
        if (channel.read(buffers) == -1) {
            throw new EOFException("Incomplete frame");
        }
    }
    header.flip();
    payload.flip();
}
```

The production handler should distinguish clean EOF between frames from truncated EOF within a frame and validate the decoded header before processing the payload. The example treats both EOF cases identically for simplicity.

### 5.2 Gathering writes

```java
static void writeFrame(SocketChannel channel, ByteBuffer header,
                       ByteBuffer payload) throws IOException {
    ByteBuffer[] buffers = {header, payload};
    while (header.hasRemaining() || payload.hasRemaining()) {
        channel.write(buffers);
    }
}
```

Both examples assume blocking mode; non-blocking implementations must preserve buffer positions and wait for readiness rather than busy-looping on zero-byte operations. Ensure a single logical writer per connection (or serialize complete frames) so concurrent sends cannot interleave frame contents.

### 5.3 Buffer management experiments

- Compare heap buffers (`allocate`) against direct buffers (`allocateDirect`).
- Compare allocating buffers per frame against reusing buffers per connection.
- Compare separate header/payload buffers against one contiguous buffer with indexed slices.
- Learn `clear()`, `flip()`, `compact()`, `remaining()`, and buffer ownership.
- Avoid retaining a slice after its backing memory is reused unless ownership is explicitly transferred or data is copied.
- Measure direct-memory consumption as well as Java heap usage; direct buffers are not universally faster.

### 5.4 Concurrency and backpressure

Start with one blocking connection, then add platform threads and virtual threads. Use `Executors.newVirtualThreadPerTaskExecutor()` for the virtual-thread server. In Java 21, avoid long blocking operations inside `synchronized` sections where possible because carrier-thread pinning can reduce scalability.

Use bounded queues between network I/O and downstream processing when asynchronous handoff is introduced. For the blocking server, a full queue can slow the producer by delaying further reads; for a selector-based server, suspend read interest and resume it when capacity becomes available. Track queue depth, rejected frames, and processing delay. Avoid unbounded queues and unbounded direct-buffer allocation.

## 6. Gradle project structure

```text
orbital-link/
├── PLANNING.md
├── README.md
├── settings.gradle
├── build.gradle
├── gradlew
├── gradlew.bat
├── gradle/wrapper/
├── orbital-protocol/
│   ├── build.gradle
│   └── src/{main,test}/java/
├── orbital-server/
│   ├── build.gradle
│   └── src/{main,test}/java/
├── orbital-simulator/
│   ├── build.gradle
│   └── src/{main,test}/java/
├── orbital-storage/       # Phase 6
├── orbital-monitor/       # Optional, later phase
└── orbital-benchmark/     # Phase 7 (basic load tools can start earlier)
```

| Module | Responsibility | Intended dependencies |
| --- | --- | --- |
| `orbital-protocol` | Records, constants, frame encoders/decoders, protocol validation | JDK only |
| `orbital-server` | Ground station, connection handling, processing, metrics | protocol; storage later |
| `orbital-simulator` | Satellite clients and configurable telemetry generation | protocol |
| `orbital-storage` | Archive persistence, reading, replay | protocol |
| `orbital-monitor` | Live telemetry and metrics display | protocol if needed |
| `orbital-benchmark` | Load orchestration and JMH benchmarks | protocol; simulator/server as needed |

Begin with only `orbital-protocol`, `orbital-server`, and `orbital-simulator`. Add other modules when they become necessary.

Initial `settings.gradle`:

```groovy
rootProject.name = 'orbital-link'
include 'orbital-protocol', 'orbital-server', 'orbital-simulator'
```

Illustrative root `build.gradle` (choose and pin a Gradle wrapper version compatible with Java 21; JUnit version shown is an example):

```groovy
subprojects {
    apply plugin: 'java'

    group = 'com.orbitallink'
    version = '0.1.0-SNAPSHOT'

    repositories {
        mavenCentral()
    }

    java {
        toolchain {
            languageVersion = JavaLanguageVersion.of(21)
        }
    }

    dependencies {
        testImplementation platform('org.junit:junit-bom:5.11.4')
        testImplementation 'org.junit.jupiter:junit-jupiter'
        testRuntimeOnly 'org.junit.platform:junit-platform-launcher'
    }

    tasks.withType(Test).configureEach {
        useJUnitPlatform()
    }
}
```

Server and simulator modules should each declare `implementation project(':orbital-protocol')` and may apply the Gradle `application` plugin once their entry points exist.

## 7. Incremental development roadmap

### Phase 1 — Binary protocol

- [ ] Define protocol constants, header and telemetry records.
- [ ] Implement header and payload encoders and decoders.
- [ ] Practice ByteBuffer position, limit, flip, and big-endian byte order.
- [ ] Write JUnit tests for round-trip serialization and exact wire bytes.
- [ ] Test malformed headers, unsupported versions/types, and invalid payload sizes.

**Exit criteria:** All protocol tests pass; an encoded telemetry frame is exactly 80 bytes and can be decoded independently of networking.

### Phase 2 — Basic TCP communication

- [ ] Implement a blocking `ServerSocketChannel` server.
- [ ] Implement a satellite client using `SocketChannel`.
- [ ] Send and receive multiple telemetry frames on one connection.
- [ ] Handle partial reads/writes, clean disconnects, and truncated frames.
- [ ] Create loopback integration tests using dynamically assigned ports.
- [ ] Implement a traditional `Socket` / stream baseline for later comparison.

**Exit criteria:** A simulator can send a continuous stream of frames that the server validates correctly, including deliberately fragmented input.

### Phase 3 — High-performance I/O

- [ ] Implement scattering reads.
- [ ] Implement gathering writes.
- [ ] Compare heap and direct buffers.
- [ ] Implement buffer reuse and slicing.
- [ ] Compare with a contiguous-buffer implementation using the same wire format.

**Exit criteria:** All implementations pass the same correctness tests, and initial measurements document the impact of buffer strategies.

### Phase 4 — Concurrency

- [ ] Establish a platform-thread-per-connection baseline.
- [ ] Implement virtual-thread-per-connection handling.
- [ ] Simulate hundreds of concurrent satellite connections, increasing gradually.
- [ ] Implement bounded queues and backpressure.
- [ ] Collect thread-safe metrics using AtomicLong or LongAdder as appropriate.
- [ ] Implement orderly shutdown and connection cleanup.

**Exit criteria:** Concurrent connections run reliably with bounded resources and observable overload behavior.

### Phase 5 — Non-blocking and asynchronous I/O

- [ ] Implement a Selector-based server as an alternative, not a replacement forced on the existing server.
- [ ] Maintain per-connection decoding state and pending write buffers.
- [ ] Handle read/write readiness, partial operations, and interest-set changes.
- [ ] Compare selector and virtual-thread implementations.
- [ ] Optionally implement an AsynchronousSocketChannel completion-handler server.

**Exit criteria:** Alternative server implementations use the same protocol and pass equivalent integration tests.

### Phase 6 — Persistent storage

- [ ] Write binary telemetry archives using FileChannel.
- [ ] Experiment with MappedByteBuffer and document mapping lifetime limitations in Java 21.
- [ ] Implement telemetry playback.
- [ ] Experiment with FileChannel.transferTo() for archive transfer.
- [ ] Handle partial file operations and define flush/durability semantics.
- [ ] Limit archive growth through configurable retention or file rotation.

**Exit criteria:** Recorded frames can be read back and replayed without loss or corruption in the tested scenarios.

### Phase 7 — Performance engineering

- [ ] Implement configurable load generators and benchmark scenarios.
- [ ] Record throughput, latency percentiles, CPU and memory consumption.
- [ ] Capture and analyze JFR recordings using Java Mission Control.
- [ ] Use JMH for codec and buffer microbenchmarks.
- [ ] Run repeated experiments and document configuration and results.
- [ ] Identify the simplest implementation meeting the measured workload requirements.

**Exit criteria:** A reproducible benchmark report compares the implementations and explains the observed trade-offs without assuming one is universally fastest.

### Optional enhancements

- Live monitoring client or JavaFX dashboard.
- Variable-length protocol frames and optional acknowledgments.
- Archive rotation, playback-rate control, and telemetry subscriptions.
- Connection rate limiting and optional TLS (benchmark separately because it changes the I/O path).
- Fault simulation: slow clients, reconnects, corrupted frames, delayed processing.

## 8. Performance testing strategy

### 8.1 Server implementations to compare

| Version | I/O model | Threading model |
| --- | --- | --- |
| V1 | Traditional Socket / streams | Platform threads |
| V2 | SocketChannel, contiguous buffer | Platform threads |
| V3 | SocketChannel, scatter/gather | Platform threads |
| V4 | SocketChannel, scatter/gather | Virtual threads |
| V5 | Non-blocking NIO | Selector event loop |
| V6 | Asynchronous NIO | Completion handlers |

For fair comparisons, vary one factor at a time where practical. Keep protocol, payload size, validation, processing, socket options, connection count, and offered workload equivalent. Benchmark storage separately from the network-only path before measuring end-to-end processing.

### 8.2 Workload planning

Let `C` be simultaneous satellite connections, `R` messages per second per connection, and `S` bytes per message (including the application header).

```text
Messages/second = C × R
Bytes/second    = C × R × S
MB/second       = C × R × S / 1,000,000
Mbps            = C × R × S × 8 / 1,000,000
GB/hour         = C × R × S × 3,600 / 1,000,000,000
```

| Connections | Messages/s per connection | Frame size | Messages/s | MB/s | Mbps | GB/hour |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 10 | 80 B | 10 | 0.0008 | 0.0064 | 0.00288 |
| 100 | 10 | 80 B | 1,000 | 0.08 | 0.64 | 0.288 |
| 1,000 | 100 | 80 B | 100,000 | 8 | 64 | 28.8 |
| 1,000 | 100 | 1,024 B | 100,000 | 102.4 | 819.2 | 368.64 |
| 10,000 | 100 | 80 B | 1,000,000 | 80 | 640 | 288 |

These are theoretical offered application-data rates, not measured performance or realistic satellite traffic estimates. They exclude TCP/IP overhead, acknowledgments, retransmissions, filesystem metadata, and optional protocol overhead. Frames larger than 80 bytes require a protocol extension or a separately defined benchmark frame type.

Start with small workloads, then gradually increase connection count and message rate. Monitor operating-system file descriptor limits, memory, socket queues, and load-generator capacity. A separate load-generator machine is preferable for end-to-end measurements if available; loopback tests are still useful for controlled experiments.

### 8.3 Metrics

| Metric | Purpose |
| --- | --- |
| Offered, received, validated, and processed messages/s | Distinguish load from completed work |
| Payload and frame bytes/s | Measure data throughput |
| Mean, median, P95, P99 latency | Observe typical and tail behavior |
| CPU utilization | Identify CPU-bound processing |
| Heap and native/direct memory | Evaluate memory footprint |
| Allocation rate | Identify allocation-heavy paths |
| GC frequency and pause duration | Assess allocation and latency effects |
| Platform and virtual thread counts | Compare concurrency strategies |
| Queue depth and time spent waiting | Observe backpressure |
| Connection failures, rejected frames, sequence gaps | Assess reliability |
| I/O read/write operation counts | Investigate scatter/gather behavior |

Define exactly what each latency metric measures. Use `System.nanoTime()` for durations within a JVM. For cross-machine one-way latency, clock synchronization is required; otherwise use round-trip acknowledgments or server-side processing durations. Track drops and timeouts alongside latency to avoid misleading results.

### 8.4 Benchmark methodology

- Record Java version, OS, hardware, JVM flags, heap settings, buffer sizes, and server implementation.
- Use the same seeded synthetic workload and equivalent processing for each implementation.
- Include warm-up, steady-state measurement, and multiple repeated trials.
- Report offered load versus achieved throughput and latency, including overload behavior.
- Use JMH for isolated operations such as encoding, decoding, and buffer manipulation; use a dedicated TCP load generator for network-level tests.
- Keep profiling settings consistent or run profiling separately to evaluate its overhead.
- Preserve raw results and summarize variability, not just the best run.

### 8.5 Java Flight Recorder

Example recording commands for a running JVM (replace `<pid>` with the actual process ID):

```bash
jcmd <pid> JFR.start name=orbital settings=profile duration=60s filename=orbital.jfr
jfr summary orbital.jfr
```

Open the recording in Java Mission Control. Examine CPU hot spots, allocation samples, garbage collection, thread activity, socket/file I/O events, and virtual-thread pinning events where available and enabled. JFR event thresholds and sampling mean event counts are not necessarily exact syscall counts. On Linux, optional OS-level tools such as `strace -c` or `perf` can supplement JFR when investigating native I/O, with their overhead taken into account.

## 9. Testing strategy

| Test level | Examples |
| --- | --- |
| Protocol unit tests | Exact sizes, known big-endian byte patterns, encode/decode round trips, malformed headers |
| Buffer tests | Position/limit transitions, reuse, slicing, insufficient capacity |
| Integration tests | TCP loopback, multiple frames, split writes, disconnects, invalid frames |
| Concurrency tests | Multiple clients, slow processors, bounded queues, orderly shutdown |
| Storage tests | Archive round trips, truncated records, replay, rotation |
| Load and stress tests | Sustained throughput, saturation, latency, memory stability |

Use deterministic tests rather than relying on arbitrary sleeps. TCP may coalesce writes, so test partial reads independently using a controlled channel/test double as well as fragmented network traffic. Verify that every server variant produces the same decoded output for identical input.

## 10. Key design decisions and learning questions

- When does scatter/gather I/O outperform a single contiguous buffer?
- Are direct buffers worthwhile for 80-byte frames, or do their allocation costs outweigh benefits?
- How much does buffer reuse reduce allocation pressure and GC activity?
- When are platform threads, virtual threads, or selectors the simplest effective choice?
- How does backpressure affect throughput, latency, and memory at saturation?
- How do small messages, batching, and TCP socket options influence results?
- When does memory-mapped I/O or `transferTo()` improve archive performance?
- Which conclusions are supported by measurements rather than assumptions?

Maintain a short decision log as the project evolves. Record the options considered, the measurement or rationale behind a decision, and any limitations.

## 11. First implementation milestone

Start with `orbital-protocol` before implementing any networking:

1. Initialize the Gradle multi-module project and Java 21 toolchain.
2. Define protocol constants and the two Java records.
3. Implement encoders and decoders.
4. Add JUnit tests for exact wire format, round trips, and invalid input.
5. Confirm that a complete telemetry frame occupies exactly 80 bytes.
6. Move on to a single blocking TCP client/server connection.

The project is successful when the implementations are correct, the trade-offs are understood, and performance claims can be supported by reproducible evidence. Maximum throughput is a learning outcome, not the only goal.

## 12. Java 21 reference documentation

- [SocketChannel](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/SocketChannel.html)
- [ServerSocketChannel](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/ServerSocketChannel.html)
- [ScatteringByteChannel](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/ScatteringByteChannel.html)
- [GatheringByteChannel](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/GatheringByteChannel.html)
- [ByteBuffer](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/ByteBuffer.html)
- [Selector](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/Selector.html)
- [AsynchronousSocketChannel](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/AsynchronousSocketChannel.html)
- [FileChannel](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/FileChannel.html)
- [JEP 444: Virtual Threads](https://openjdk.org/jeps/444)
- [JMH](https://openjdk.org/projects/code-tools/jmh/)
