package com.orbitallink.protocol;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

class MessageHeaderCodecTest {

    private ByteBuffer createValidMessageHeaderBuffer() {
        ByteBuffer buffer = ByteBuffer.allocate(MessageHeader.SIZE);
        buffer.order(ByteOrder.BIG_ENDIAN);
        buffer.putInt(ProtocolConstants.MAGIC_NUMBER);
        buffer.putShort(ProtocolConstants.VERSION);
        buffer.putShort(ProtocolConstants.MESSAGE_TYPE);
        buffer.putInt(1); // valid satellite ID
        buffer.putLong(0L); // valid sequence number
        buffer.putLong(0L); // valid timestamp
        buffer.putInt(ProtocolConstants.PAYLOAD_SIZE);
        return buffer;
    }

    @Test
    void shouldEncodeAndDecodeMessageHeader() throws ProtocolException {
        MessageHeader expected = new MessageHeader(
                ProtocolConstants.MAGIC_NUMBER,
                ProtocolConstants.VERSION,
                ProtocolConstants.MESSAGE_TYPE,
                1,
                42L,
                1700000000000L,
                ProtocolConstants.PAYLOAD_SIZE
            );
        ByteBuffer buffer = ByteBuffer.allocate(MessageHeader.SIZE);
        MessageHeaderCodec.encode(expected, buffer);
        buffer.flip();
        MessageHeader actual = MessageHeaderCodec.decode(buffer);
        assertEquals(expected, actual);
    }

    @Test
    void shouldThrowExceptionForInvalidBuffer() {
        ByteBuffer buffer = ByteBuffer.allocate(1);
        ProtocolException ex = assertThrows(ProtocolException.class, () -> MessageHeaderCodec.decode(buffer));
        assertEquals("buffer underflow", ex.getMessage());
    }

    @Test
    void shouldThrowExceptionForInvalidMagicNumber() {
        ByteBuffer buffer = createValidMessageHeaderBuffer();
        buffer.putInt(0, 0xFF52424C); // invalid magic number at offset 0
        buffer.flip();
        ProtocolException ex = assertThrows(ProtocolException.class, () -> MessageHeaderCodec.decode(buffer));
        assertEquals("bad magic: 0xFF52424C", ex.getMessage());
    }
    
    @Test
    void shouldThrowExceptionForInvalidVersion() {
        ByteBuffer buffer = createValidMessageHeaderBuffer();
        buffer.putShort(4, (short) 999); // invalid version at offset 4
        buffer.flip();
        ProtocolException ex = assertThrows(ProtocolException.class, () -> MessageHeaderCodec.decode(buffer));
        assertEquals("bad version: 999", ex.getMessage());
    }
    
    @Test
    void shouldThrowExceptionForInvalidMessageType() {
        ByteBuffer buffer = createValidMessageHeaderBuffer();
        buffer.putShort(6, (short) 999); // invalid message type at offset 6
        buffer.flip();
        ProtocolException ex = assertThrows(ProtocolException.class, () -> MessageHeaderCodec.decode(buffer));
        assertEquals("bad message type: 999", ex.getMessage());
    }
    
    @Test
    void shouldDecodeValidHeader() {
        ByteBuffer buffer = createValidMessageHeaderBuffer();
        buffer.flip();
        MessageHeader header = assertDoesNotThrow(() -> MessageHeaderCodec.decode(buffer));
        assertEquals(1, header.satelliteId());
    }

    @Test
    void shouldThrowExceptionForSatelliteIdTooLarge() {
        ByteBuffer buffer = createValidMessageHeaderBuffer();
        buffer.putInt(8, ProtocolConstants.MAX_SATELLITE_ID + 1); // invalid satellite ID at offset 8
        buffer.flip();
        ProtocolException ex = assertThrows(ProtocolException.class, () -> MessageHeaderCodec.decode(buffer));
        assertEquals("bad satellite ID: " + (ProtocolConstants.MAX_SATELLITE_ID + 1), ex.getMessage());
    }
    
    @Test
    void shouldThrowExceptionForSatelliteIdTooSmall() {
        ByteBuffer buffer = createValidMessageHeaderBuffer();
        buffer.putInt(8, 0); // invalid satellite ID at offset 8
        buffer.flip();
        ProtocolException ex = assertThrows(ProtocolException.class, () -> MessageHeaderCodec.decode(buffer));
        assertEquals("bad satellite ID: 0", ex.getMessage());
    }
    
    @Test
    void shouldAcceptSatelliteId_Max() {
        ByteBuffer buffer = createValidMessageHeaderBuffer();
        buffer.putInt(8, ProtocolConstants.MAX_SATELLITE_ID); // valid satellite ID at offset 8
        buffer.flip();
        MessageHeader header = assertDoesNotThrow(() -> MessageHeaderCodec.decode(buffer));
        assertEquals(ProtocolConstants.MAX_SATELLITE_ID, header.satelliteId());
    }

    @Test
    void shouldThrowExceptionForInvalidSequenceNumber() {
        ByteBuffer buffer = createValidMessageHeaderBuffer();
        buffer.putLong(12, -1L); // invalid sequence number at offset 12
        buffer.flip();
        ProtocolException ex = assertThrows(ProtocolException.class, () -> MessageHeaderCodec.decode(buffer));
        assertEquals("bad sequence number: -1", ex.getMessage());
    }

    @Test
    void shouldThrowExceptionForInvalidTimestamp() {
        ByteBuffer buffer = createValidMessageHeaderBuffer();
        buffer.putLong(20, -1L); // invalid timestamp at offset 20
        buffer.flip();
        ProtocolException ex = assertThrows(ProtocolException.class, () -> MessageHeaderCodec.decode(buffer));
        assertEquals("bad timestamp: -1", ex.getMessage());
    }
    
    @Test
    void shouldThrowExceptionForInvalidPayloadLength() {
        ByteBuffer buffer = createValidMessageHeaderBuffer();
        buffer.putInt(28, 999); // invalid payload length at offset 28
        buffer.flip();
        ProtocolException ex = assertThrows(ProtocolException.class, () -> MessageHeaderCodec.decode(buffer));
        assertEquals("bad payload length: 999", ex.getMessage());
    }

    @Test
    void shouldDecodeFromNonZeroPosition() {
        ByteBuffer buffer = ByteBuffer.allocate(40);
        buffer.put(new byte[8]); // filler bytes
        ByteBuffer validHeader = createValidMessageHeaderBuffer();
        validHeader.flip();
        buffer.put(validHeader);
        buffer.flip();
        buffer.position(8); // skip the filler bytes
        MessageHeader header = assertDoesNotThrow(() -> MessageHeaderCodec.decode(buffer));
        assertEquals(1, header.satelliteId());
        assertEquals(40, buffer.position()); // decode consumed exactly 32 bytes
    }
}
