package com.startup.social.transport.shared;

import com.startup.social.entity.ContextType;
import com.startup.social.exception.BadRequestException;
import com.startup.social.exception.EnumParam;

import java.util.Locale;

/** İstekten gelen değerlerin ortak kontrolleri. */
public final class Inputs {

    private Inputs() {
    }

    public static ContextType context(String rawContext) {
        if (rawContext == null || rawContext.isBlank()) {
            throw new BadRequestException("Route context is required");
        }
        return EnumParam.parse(ContextType.class, rawContext, "context");
    }

    public static void checkCoordinate(Double latitude, Double longitude, String label) {
        if (latitude == null || longitude == null) {
            throw new BadRequestException(capitalize(label) + " latitude and longitude are required");
        }
        if (latitude < -90 || latitude > 90) {
            throw new BadRequestException(capitalize(label) + " latitude is outside the valid range");
        }
        if (longitude < -180 || longitude > 180) {
            throw new BadRequestException(capitalize(label) + " longitude is outside the valid range");
        }
    }

    public static String capitalize(String value) {
        if (value == null || value.isBlank()) {
            return value;
        }
        return value.substring(0, 1).toUpperCase(Locale.ROOT) + value.substring(1);
    }

    /** Mesafe bilinmiyorsa sıralamada en sona düşsün. */
    public static int metersOrFar(Integer meters) {
        return meters == null ? Integer.MAX_VALUE / 4 : meters;
    }
}
