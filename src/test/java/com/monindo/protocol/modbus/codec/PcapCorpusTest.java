package com.monindo.protocol.modbus.codec;

import static org.assertj.core.api.Assertions.assertThat;

import com.monindo.protocol.modbus.DecodeException;
import com.monindo.protocol.modbus.FunctionCode;
import com.monindo.protocol.modbus.kb.Kb;
import com.monindo.protocol.modbus.kb.Requirement;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Every Modbus/TCP payload of the lab capture goes through the decoders. The capture holds hostile probes too, so a
 * payload may be refused, but only with a DecodeException.
 */
class PcapCorpusTest {

    private static final int LINUX_COOKED_V2 = 276;

    private record Segment(int sourcePort, int destinationPort, byte[] payload) {
    }

    @Test
    @Tag("security")
    @Requirement({"SEC-DEC-001", "SEC-DEC-003"})
    void everyCapturedPayloadDecodesOrIsRefused() throws IOException {
        Kb.assumePrivateTree("The lab capture");
        int requests = 0;
        int responses = 0;
        for (Segment segment : segments()) {
            boolean response = segment.sourcePort() < 1024 || segment.sourcePort() < segment.destinationPort();
            byte[] stream = segment.payload();
            int at = 0;
            while (stream.length - at >= Limits.MBAP_HEADER) {
                try {
                    Mbap.Header header = Mbap.decodeHeader(Arrays.copyOfRange(stream, at, stream.length));
                    int end = at + Limits.MBAP_HEADER + header.pduLength();
                    if (end > stream.length) {
                        break;
                    }
                    byte[] pdu = Arrays.copyOfRange(stream, at + Limits.MBAP_HEADER, end);
                    at = end;
                    if (response) {
                        int function = pdu[0] & 0x7F;
                        if (function != 0) {
                            PduCodec.decodeResponse(pdu, new FunctionCode(function));
                            responses++;
                        }
                    } else {
                        PduCodec.decodeRequest(pdu);
                        requests++;
                    }
                } catch (DecodeException refused) {
                    if (at < stream.length && refused.reason() == DecodeException.Reason.LENGTH_MISMATCH) {
                        break;
                    }
                }
            }
        }
        assertThat(requests).isGreaterThan(20);
        assertThat(responses).isGreaterThan(20);
    }

    /** A classic pcap reader for IPv4 TCP in the Linux cooked v2 link type, which the lab writes. */
    private static List<Segment> segments() throws IOException {
        ByteBuffer file = ByteBuffer.wrap(Files.readAllBytes(
                Kb.basedir().resolve("src/test/fixtures/packet-corpus/tcp-wave1.pcap")));
        file.order(ByteOrder.LITTLE_ENDIAN);
        assertThat(file.getInt(0)).isEqualTo(0xA1B2C3D4);
        assertThat(file.getInt(20)).isEqualTo(LINUX_COOKED_V2);
        file.position(24);
        List<Segment> segments = new ArrayList<>();
        while (file.remaining() >= 16) {
            file.position(file.position() + 8);
            int captured = file.getInt();
            file.getInt();
            byte[] packet = new byte[captured];
            file.get(packet);
            ByteBuffer p = ByteBuffer.wrap(packet);
            if (p.getShort(0) != 0x0800 || packet.length < 40 || packet[29] != 6) {
                continue;
            }
            int ip = 20;
            int tcp = ip + (packet[ip] & 0x0F) * 4;
            int data = tcp + ((packet[tcp + 12] & 0xF0) >>> 4) * 4;
            int end = ip + (p.getShort(ip + 2) & 0xFFFF);
            if (end > data && end <= packet.length) {
                segments.add(new Segment(p.getShort(tcp) & 0xFFFF, p.getShort(tcp + 2) & 0xFFFF,
                        Arrays.copyOfRange(packet, data, end)));
            }
        }
        return segments;
    }
}
