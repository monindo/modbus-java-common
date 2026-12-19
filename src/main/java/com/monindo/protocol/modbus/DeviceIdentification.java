package com.monindo.protocol.modbus;

import java.util.List;
import java.util.Objects;

/**
 * The content of one Read Device Identification answer (function 43, MEI type 14), section 6.21 of the application
 * protocol specification.
 *
 * <p>The objects 0 to 2 are the vendor name, the product code and the revision. Each device that has an
 * identification gives them. The objects 0 to 6 hold ASCII text:
 * {@snippet :
 * String vendor = new String(object.value().toByteArray(), StandardCharsets.US_ASCII);
 * }
 *
 * <p>One answer can hold only a part of the objects. Then {@code moreFollows} is {@code true}: ask again from
 * {@code nextObjectId} to get the next part.
 *
 * @param conformityLevel the conformity level byte of the device, 0 to 255
 * @param moreFollows     {@code true} if the device has more objects for the same request
 * @param nextObjectId    the object to ask next when {@code moreFollows} is {@code true}, 0 to 255
 * @param objects         the objects of this answer, at most 255, in the order of the answer
 * @spec https://www.modbus.org/file/secure/modbusprotocolspecification.pdf
 *       MODBUS Application Protocol Specification V1.1b3
 */
public record DeviceIdentification(int conformityLevel, boolean moreFollows, int nextObjectId,
        List<DeviceIdentification.DeviceObject> objects) {

    /**
     * One identification object.
     *
     * @param id    the object id, 0 to 255
     * @param value the raw value, at most 244 bytes
     */
    public record DeviceObject(int id, DataBytes value) {

        /**
         * Creates an object.
         *
         * @param id    0 to 255
         * @param value at most 244 bytes
         * @throws IllegalArgumentException if the id or the length is out of range
         */
        public DeviceObject {
            Objects.requireNonNull(value, "value");
            if (id < 0 || id > 0xFF || value.length() > 244) {
                throw new IllegalArgumentException("device object id or length out of range: " + id);
            }
        }
    }

    /**
     * Creates the content and copies the list.
     *
     * @param conformityLevel 0 to 255
     * @param moreFollows     more objects exist
     * @param nextObjectId    0 to 255
     * @param objects         the objects, at most 255
     * @throws IllegalArgumentException if a field is out of range
     */
    public DeviceIdentification {
        objects = List.copyOf(objects);
        if (conformityLevel < 0 || conformityLevel > 0xFF || nextObjectId < 0 || nextObjectId > 0xFF
                || objects.size() > 0xFF) {
            throw new IllegalArgumentException("device identification field out of range");
        }
    }
}
