package org.rutebanken.sobek.model.vehicle;

import java.math.BigInteger;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The custom properties of a passenger capacity: native properties in Sobek (columns and GraphQL fields) that NeTEx
 * has as key values in the key list. A custom property is never stored as a key value in Sobek, as an export would
 * then have the key twice, which the NeTEx schema does not accept.
 * <p>
 * To add one: add the field to {@link PassengerCapacityStructure}, a column, a GraphQL field, and an entry here.
 */
public final class PassengerCapacityCustomProperties {

    /**
     * @param key          the key in the NeTEx key list
     * @param toKeyValue   the value of the property as a key value, or null if the property is not set
     * @param fromKeyValue sets the property from a key value; null clears it
     */
    public record Property(
            String key,
            Function<PassengerCapacityStructure, String> toKeyValue,
            BiConsumer<PassengerCapacityStructure, String> fromKeyValue) {
    }

    public static final List<Property> ALL = List.of(
            new Property("MaximumCapacity",
                    c -> c.getMaximumCapacity() == null ? null : c.getMaximumCapacity().toString(),
                    (c, value) -> c.setMaximumCapacity(value == null ? null : new BigInteger(value)))
    );

    private static final Set<String> KEYS = ALL.stream().map(Property::key).collect(Collectors.toUnmodifiableSet());

    private PassengerCapacityCustomProperties() {
    }

    /** The NeTEx keys of all custom properties. */
    public static Set<String> keys() {
        return KEYS;
    }
}
