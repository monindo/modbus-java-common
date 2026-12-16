package com.monindo.protocol.modbus;

import java.util.List;
import java.util.Objects;

/**
 * The content of a Read Device Identification answer.
 *
 * @param conformityLevel the conformity level byte, 0 to 255
 * @param moreFollows     {@code true} if more objects exist
 * @param nextObjectId    the object id to ask next, 0 to 255
 * @param objects         the objects, at most 255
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
         * Validates the content.
         *
         * @param id    0 to 255
         * @param value at most 244 bytes
         */
        public DeviceObject {
            Objects.requireNonNull(value, "value");
            if (id < 0 || id > 0xFF || value.length() > 244) {
                throw new IllegalArgumentException("device object id or length out of range: " + id);
            }
        }
    }

    /**
     * Validates the content and copies the list.
     *
     * @param conformityLevel 0 to 255
     * @param moreFollows     more objects exist
     * @param nextObjectId    0 to 255
     * @param objects         the objects
     */
    public DeviceIdentification {
        objects = List.copyOf(objects);
        if (conformityLevel < 0 || conformityLevel > 0xFF || nextObjectId < 0 || nextObjectId > 0xFF
                || objects.size() > 0xFF) {
            throw new IllegalArgumentException("device identification field out of range");
        }
    }
}
