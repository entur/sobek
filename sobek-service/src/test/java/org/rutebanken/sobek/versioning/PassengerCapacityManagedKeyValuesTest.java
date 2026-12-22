package org.rutebanken.sobek.versioning;

import org.junit.jupiter.api.Test;
import org.rutebanken.sobek.model.vehicle.PassengerCapacity;
import org.rutebanken.sobek.model.vehicle.VehicleType;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** The custom properties of a passenger capacity are never kept as key values, also when the capacity is nested in a vehicle type. */
class PassengerCapacityManagedKeyValuesTest {

    @Test
    void capacityKeepsOnlyUnmanagedKeyValues() {
        var capacity = capacityWithKeyValues();

        capacity.removeManagedKeyValues();

        assertEquals(List.of("colour"), keys(capacity));
    }

    @Test
    void vehicleTypeStripsManagedKeyValuesOfItsCapacity() {
        var vehicleType = new VehicleType();
        vehicleType.addKeyValue("Draft", "9");
        vehicleType.addKeyValue("colour", "red");
        vehicleType.setPassengerCapacity(capacityWithKeyValues());

        vehicleType.removeManagedKeyValues();

        assertEquals(List.of("colour"), keys(vehicleType));
        assertEquals(List.of("colour"), keys(vehicleType.getPassengerCapacity()));
    }

    @Test
    void vehicleTypeWithoutCapacityStillStrips() {
        var vehicleType = new VehicleType();
        vehicleType.addKeyValue("Draft", "9");

        assertDoesNotThrow(vehicleType::removeManagedKeyValues);
        assertEquals(List.of(), keys(vehicleType));
    }

    private static PassengerCapacity capacityWithKeyValues() {
        var capacity = new PassengerCapacity();
        capacity.addKeyValue("MaximumCapacity", "9");
        capacity.addKeyValue("colour", "red");
        return capacity;
    }

    private static List<String> keys(org.rutebanken.sobek.model.DataManagedObjectStructure object) {
        return object.getKeyValues().stream().map(kv -> kv.getKey()).toList();
    }
}
