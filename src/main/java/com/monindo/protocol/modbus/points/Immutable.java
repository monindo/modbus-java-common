package com.monindo.protocol.modbus.points;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a class whose instances never change. Static analysis reads it from the class file: without it, a method such
 * as {@code address()} looks like one that changes the object.
 */
@Retention(RetentionPolicy.CLASS)
@Target(ElementType.TYPE)
@interface Immutable {
}
