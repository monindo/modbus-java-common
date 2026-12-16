/**
 * PDU codecs and MBAP, RTU and ASCII framing. Exported to the client and server modules only. Every decoder reads
 * inside a bounded view and reports bad input with {@link com.monindo.protocol.modbus.DecodeException} only.
 */
package com.monindo.protocol.modbus.codec;
