/**
 * Points: the named values of a device, and the maps that hold them. Modbus has no names and no datatypes, so the
 * application gives them, from the manual of the device. This package does no I/O on a network: a point says where a
 * value is, and turns registers into a value and back.
 *
 * <p>Build a point in code, or load a map from a CSV file. Both give the same {@link Point} objects.
 *
 * {@snippet class=JavadocSnippetsTest region=build-points}
 *
 * <p>All types are immutable and thread-safe, except {@link Point.Builder}. No method accepts {@code null}.
 */
package com.monindo.protocol.modbus.points;
