package org.rutebanken.sobek.versioning;

import org.junit.jupiter.api.Test;
import org.rutebanken.sobek.model.vehicle.BusClassEnumeration;
import org.rutebanken.sobek.model.vehicle.ShipClassEnumeration;
import org.rutebanken.sobek.model.vehicle.VehicleType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class VersionCopyMapperCustomPropertiesTest {

    @Autowired
    private VersionCopyMapper mapper;

    @Test
    void copyKeepsCustomPropertiesAndDropsTheirKeyValues() {
        var source = new VehicleType();
        source.setDraft(new BigDecimal("2.5"));
        source.setShipClass(ShipClassEnumeration.CLASS_D);
        source.setTruckCapacity(12);
        source.setSmallVehicleCapacity(40);
        source.setBusClass(BusClassEnumeration.CLASS_1);
        source.setMaxAxleLoad(new BigDecimal("11.5"));
        source.setMaxCargoWeight(new BigDecimal("3000"));
        source.addKeyValue("Draft", "9");
        source.addKeyValue("colour", "red");

        VehicleType copy = mapper.copy(source);

        assertEquals(new BigDecimal("2.5"), copy.getDraft());
        assertEquals(ShipClassEnumeration.CLASS_D, copy.getShipClass());
        assertEquals(12, copy.getTruckCapacity());
        assertEquals(40, copy.getSmallVehicleCapacity());
        assertEquals(BusClassEnumeration.CLASS_1, copy.getBusClass());
        assertEquals(new BigDecimal("11.5"), copy.getMaxAxleLoad());
        assertEquals(new BigDecimal("3000"), copy.getMaxCargoWeight());
        assertTrue(copy.getKeyValues().stream().noneMatch(kv -> "Draft".equals(kv.getKey())));
        assertTrue(copy.getKeyValues().stream().anyMatch(kv -> "colour".equals(kv.getKey())));
    }
}
