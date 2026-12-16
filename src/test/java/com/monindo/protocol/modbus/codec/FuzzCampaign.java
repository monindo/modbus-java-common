package com.monindo.protocol.modbus.codec;

import com.monindo.protocol.modbus.DecodeException;
import com.monindo.protocol.modbus.FunctionCode;
import com.monindo.protocol.modbus.UnitId;
import com.monindo.protocol.modbus.support.Campaign;
import com.monindo.protocol.modbus.transport.CertificateRole;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Long fuzz run of the decoders: PDU, MBAP, RTU, ASCII, padding and the certificate role. It is not part of the
 * build: run it with {@code -Dtest=FuzzCampaign}.
 */
@Tag("campaign")
class FuzzCampaign {

    @Test
    void decoders() throws Exception {
        Campaign campaign = new Campaign("codec");
        List<byte[]> requests = Samples.requests().stream().map(PduCodec::encode).toList();
        List<byte[]> responses = Samples.responses().stream().map(PduCodec::encode).toList();
        campaign.run((worker, random) -> {
            RtuDecoder rtuRequests = new RtuDecoder(RtuDecoder.Direction.REQUEST);
            RtuDecoder rtuResponses = new RtuDecoder(RtuDecoder.Direction.RESPONSE);
            AsciiDecoder ascii = new AsciiDecoder();
            while (campaign.next()) {
                boolean request = random.nextBoolean();
                List<byte[]> pool = request ? requests : responses;
                byte[] pdu = Campaign.mutate(random, pool.get(random.nextInt(pool.size())));
                byte[] input = pdu;
                try {
                    input = one(random, request, pdu, request ? rtuRequests : rtuResponses, ascii, campaign);
                } catch (DecodeException refused) {
                    campaign.outcome("refused " + refused.reason());
                } catch (Throwable e) {
                    campaign.fail(e.toString(), input);
                }
            }
        });
        campaign.finish();
    }

    private static byte[] one(Random random, boolean request, byte[] pdu, RtuDecoder rtu, AsciiDecoder ascii,
            Campaign campaign) {
        switch (random.nextInt(5)) {
            case 0 -> {
                Padding.trimRequest(pdu);
                Padding.trimResponse(pdu);
                if (request) {
                    ModbusRequest decoded = PduCodec.decodeRequest(pdu);
                    same(decoded, PduCodec.decodeRequest(PduCodec.encode(decoded)));
                } else {
                    FunctionCode expected = new FunctionCode(pdu.length == 0 ? 3 : Math.max(1, pdu[0] & 0x7F));
                    ModbusResponse decoded = PduCodec.decodeResponse(pdu, expected);
                    same(decoded, PduCodec.decodeResponse(PduCodec.encode(decoded), expected));
                }
                campaign.outcome("pdu accepted");
                return pdu;
            }
            case 1 -> {
                byte[] adu = new byte[Math.min(pdu.length, Limits.PDU_MAX) + Limits.MBAP_HEADER];
                adu[5] = (byte) (adu.length - 6);
                System.arraycopy(pdu, 0, adu, Limits.MBAP_HEADER, adu.length - Limits.MBAP_HEADER);
                byte[] mutated = Campaign.mutate(random, adu);
                Mbap.decode(mutated);
                campaign.outcome("mbap accepted");
                return mutated;
            }
            case 2, 3 -> {
                boolean isRtu = random.nextBoolean();
                int size = Math.max(1, Math.min(pdu.length, Limits.PDU_MAX));
                byte[] unit = Arrays.copyOf(pdu, size);
                UnitId address = new UnitId(1 + random.nextInt(247));
                byte[] frame = isRtu ? RtuFramer.encode(address, unit) : AsciiFramer.encode(address, unit);
                byte[] mutated = random.nextBoolean() ? Campaign.mutate(random, frame) : frame;
                for (int at = 0; at < mutated.length; ) {
                    int count = 1 + random.nextInt(mutated.length - at);
                    int frames = isRtu ? rtu.accept(mutated, at, count).size() : ascii.accept(mutated, at, count).size();
                    campaign.outcome((isRtu ? "rtu" : "ascii") + (frames > 0 ? " frames" : " waiting"));
                    at += count;
                }
                if (isRtu && random.nextBoolean()) {
                    rtu.endOfFrame();
                }
                if (rtu.buffered() > Limits.RTU_ADU_MAX) {
                    throw new AssertionError("RTU buffer above the frame limit: " + rtu.buffered());
                }
                return mutated;
            }
            default -> {
                byte[] role = Campaign.mutate(random, new byte[] {4, 7, 12, 5, 'a', 'd', 'm', 'i', 'n'});
                CertificateRole.parse(role);
                campaign.outcome("role accepted");
                return role;
            }
        }
    }

    private static void same(Object first, Object second) {
        if (!first.equals(second)) {
            throw new AssertionError("decode, encode, decode changed the unit: " + first + " / " + second);
        }
    }
}
