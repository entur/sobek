package org.rutebanken.sobek.netex.mapping.mapstruct;

import org.junit.jupiter.api.Test;
import org.entur.netex2.model.*;
import org.rutebanken.sobek.model.vehicle.HybridCategoryEnumeration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
public class VehicleTypeMapperTest extends DataManagedObjectStructureMapperTestBase<
    VehicleType,
    org.rutebanken.sobek.model.vehicle.VehicleType>{

    @Autowired
    private VehicleTypeMapper mapper;

    protected VehicleTypeMapperTest() {
        super(VehicleType.class, org.rutebanken.sobek.model.vehicle.VehicleType.class);
    }

    @Override
    protected org.rutebanken.sobek.model.vehicle.VehicleType mapToSobek(VehicleType source) {
        return mapper.mapToSobek(source, context);
    }

    @Override
    protected VehicleType mapToNetex(org.rutebanken.sobek.model.vehicle.VehicleType source) {
        return mapper.mapToNetex(source, context);
    }


    @Test
    void testMapperIsInjected() {
        assertNotNull(mapper, "Mapper should be injected by Spring");
    }

    @Test
    void testKindIsContractualForContractualCodespaceId() {
        VehicleType netex = new VehicleType().withId("CVT:VehicleType:1").withVersion("1");
        assertEquals(org.rutebanken.sobek.model.vehicle.VehicleTypeKindEnumeration.CONTRACTUAL, mapToSobek(netex).getVehicleTypeKind());
    }

    @Test
    void testKindIsPhysicalForAnyOtherId() {
        VehicleType netex = new VehicleType().withId("VT:Bus:1").withVersion("1");
        assertEquals(org.rutebanken.sobek.model.vehicle.VehicleTypeKindEnumeration.PHYSICAL, mapToSobek(netex).getVehicleTypeKind());
    }

    @Test
    void testKindIsPhysicalWithoutId() {
        assertEquals(org.rutebanken.sobek.model.vehicle.VehicleTypeKindEnumeration.PHYSICAL, mapToSobek(new VehicleType()).getVehicleTypeKind());
    }

    @Test
    void testImportDoesNotKeepCustomPropertiesAsKeyValues() {
        VehicleType netex = new VehicleType().withId("NMR:VehicleType:1").withVersion("1");
        netex.withKeyList(new KeyListStructure().withKeyValue(
                new KeyValueStructure().withKey("FormDragCoefficient").withValue("0.4"),
                new KeyValueStructure().withKey("RollResistanceCoefficient").withValue("0.01"),
                new KeyValueStructure().withKey("MaximumEngineEffectKW").withValue("250"),
                new KeyValueStructure().withKey("HybridCategory").withValue("chargeable"),
                new KeyValueStructure().withKey("colour").withValue("red")));

        var sobek = mapToSobek(netex);

        assertEquals(BigDecimal.valueOf(0.4), sobek.getFormDragCoefficient());
        assertEquals(HybridCategoryEnumeration.CHARGEABLE, sobek.getHybridCategory());
        assertEquals(java.util.List.of("colour"), sobek.getKeyValues().stream().map(org.rutebanken.sobek.model.KeyValue::getKey).toList());
    }

    @Test
    void testExportHasCustomKeysOnceEvenWithStaleKeyValues() {
        var sobek = new org.rutebanken.sobek.model.vehicle.VehicleType();
        sobek.setNetexId("NMR:VehicleType:1");
        sobek.setFormDragCoefficient(BigDecimal.valueOf(0.4));
        sobek.setHybridCategory(HybridCategoryEnumeration.CHARGEABLE);
        // Stale key values, as saved before they were columns
        sobek.addKeyValue("FormDragCoefficient", "0.3");
        sobek.addKeyValue("RollResistanceCoefficient", "0.01");
        sobek.addKeyValue("colour", "red");

        VehicleType netex = mapToNetex(sobek);

        var keys = netex.getKeyList().getKeyValue().stream().map(KeyValueStructure::getKey).toList();
        assertEquals(1, keys.stream().filter("FormDragCoefficient"::equals).count());
        assertEquals(1, keys.stream().filter("HybridCategory"::equals).count());
        assertFalse(keys.contains("RollResistanceCoefficient"), "A key value is not exported when the column is empty");
        assertTrue(keys.contains("colour"));
        assertEquals("0.4", netex.getKeyList().getKeyValue().stream()
                .filter(kv -> "FormDragCoefficient".equals(kv.getKey())).findFirst().orElseThrow().getValue());
    }

    @Test
    void testImportExportRoundTripKeepsCustomKeysOnce() {
        VehicleType netex = new VehicleType().withId("NMR:VehicleType:1").withVersion("1");
        netex.withKeyList(new KeyListStructure().withKeyValue(
                new KeyValueStructure().withKey("MaximumEngineEffectKW").withValue("250")));

        VehicleType exported = mapToNetex(mapToSobek(netex));

        assertEquals(1, exported.getKeyList().getKeyValue().stream()
                .filter(kv -> "MaximumEngineEffectKW".equals(kv.getKey())).count());
    }

    @Test
    void testExportWritesBigDecimalWithoutExponent() {
        var sobek = new org.rutebanken.sobek.model.vehicle.VehicleType();
        sobek.setNetexId("NMR:VehicleType:1");
        sobek.setMaximumEngineEffectKW(new BigDecimal("1E+2"));

        VehicleType netex = mapToNetex(sobek);

        assertEquals("100", netex.getKeyList().getKeyValue().stream()
                .filter(kv -> "MaximumEngineEffectKW".equals(kv.getKey())).findFirst().orElseThrow().getValue());
    }

    @Test
    void testExportDoesNotWriteKindAsKeyValue() {
        var sobek = new org.rutebanken.sobek.model.vehicle.VehicleType();
        sobek.setNetexId("CVT:VehicleType:1");
        sobek.setVehicleTypeKind(org.rutebanken.sobek.model.vehicle.VehicleTypeKindEnumeration.CONTRACTUAL);

        VehicleType netex = mapToNetex(sobek);

        assertEquals("CVT:VehicleType:1", netex.getId());
        boolean hasKindKey = netex.getKeyList() != null && netex.getKeyList().getKeyValue().stream()
                .anyMatch(kv -> "VehicleTypeKind".equals(kv.getKey()));
        assertFalse(hasKindKey);
    }

    @Test
    void testMapToSobek() {
        // Given
        VehicleType netexVehicleType = new VehicleType();
        netexVehicleType.setId("VT:Bus:1");
        netexVehicleType.setVersion("1");
        netexVehicleType.setLowFloor(true);
        netexVehicleType.setLength(new BigDecimal("12.5"));
        netexVehicleType.setWidth(new BigDecimal("2.5"));
        netexVehicleType.setHeight(new BigDecimal("3.2"));
        netexVehicleType.setWeight(new BigDecimal("12000"));
        netexVehicleType.setMaximumVelocity(new BigDecimal("100"));
        netexVehicleType.setEuroClass("Euro6");
        netexVehicleType.setTransportMode(AllPublicTransportModesEnumeration.BUS);
        netexVehicleType.withKeyList(new KeyListStructure().withKeyValue(
                new KeyValueStructure().withKey("FormDragCoefficient").withValue("0.4"),
                new KeyValueStructure().withKey("MaximumEngineEffectKW").withValue("500"),
                new KeyValueStructure().withKey("HybridCategory").withValue("chargeable")
        ));

        // Passenger capacity
        PassengerCapacityStructure capacity = new PassengerCapacityStructure();
        capacity.setSeatingCapacity(BigInteger.valueOf(50));
        capacity.setStandingCapacity(BigInteger.valueOf(30));
        capacity.setTotalCapacity(BigInteger.valueOf(80));
        netexVehicleType.setPassengerCapacity(capacity);

        // Fuel types
        netexVehicleType.withFuelTypes(Arrays.asList(
                FuelTypeEnumeration.DIESEL,
                FuelTypeEnumeration.BATTERY
        ));

        // Propulsion types
        netexVehicleType.withPropulsionTypes(Arrays.asList(
                PropulsionTypeEnumeration.COMBUSTION,
                PropulsionTypeEnumeration.ELECTRIC
        ));

        // Deck plan reference
        DeckPlanRefStructure deckPlanRef = new DeckPlanRefStructure();
        deckPlanRef.setRef("DP:1");
        netexVehicleType.setDeckPlanRef(deckPlanRef);

        // When
        org.rutebanken.sobek.model.vehicle.VehicleType sobekVehicleType =
                mapper.mapToSobek(netexVehicleType, context);

        // Then
        assertNotNull(sobekVehicleType);
        assertEquals(1, sobekVehicleType.getVersion());
        assertTrue(sobekVehicleType.getLowFloor());
        assertEquals(new BigDecimal("12.5"), sobekVehicleType.getLength());
        assertEquals(new BigDecimal("2.5"), sobekVehicleType.getWidth());
        assertEquals(new BigDecimal("3.2"), sobekVehicleType.getHeight());
        assertEquals(new BigDecimal("12000"), sobekVehicleType.getWeight());
        assertEquals(new BigDecimal("100"), sobekVehicleType.getMaximumVelocity());
        assertEquals("Euro6", sobekVehicleType.getEuroClass());
        assertEquals(org.rutebanken.sobek.model.vehicle.AllPublicTransportModesEnumeration.BUS, sobekVehicleType.getTransportMode());

        // Check passenger capacity
        assertNotNull(sobekVehicleType.getPassengerCapacity());
        assertEquals(BigInteger.valueOf(50), sobekVehicleType.getPassengerCapacity().getSeatingCapacity());
        assertEquals(BigInteger.valueOf(30), sobekVehicleType.getPassengerCapacity().getStandingCapacity());

        // Check fuel types
        assertNotNull(sobekVehicleType.getFuelTypes());
        assertEquals(2, sobekVehicleType.getFuelTypes().size());
        assertTrue(sobekVehicleType.getFuelTypes().contains(org.rutebanken.sobek.model.vehicle.FuelTypeEnumeration.DIESEL));
        assertTrue(sobekVehicleType.getFuelTypes().contains(org.rutebanken.sobek.model.vehicle.FuelTypeEnumeration.BATTERY));

        // Check propulsion types
        assertNotNull(sobekVehicleType.getPropulsionTypes());
        assertEquals(2, sobekVehicleType.getPropulsionTypes().size());

        assertEquals(BigDecimal.valueOf(0.4), sobekVehicleType.getFormDragCoefficient());
        assertNull(sobekVehicleType.getRollResistanceCoefficient());
        assertEquals(BigDecimal.valueOf(500), sobekVehicleType.getMaximumEngineEffectKW());
        assertEquals(HybridCategoryEnumeration.CHARGEABLE, sobekVehicleType.getHybridCategory());

        // Check deck plan ref is stored
        //assertNotNull(sobekVehicleType.getDeckPlanRef());
        //assertEquals("DP:1", sobekVehicleType.getDeckPlanRef().getRef());
    }

    @Test
    void testMapToNetex() {
        // Given
        org.rutebanken.sobek.model.vehicle.VehicleType sobekVehicleType =
                new org.rutebanken.sobek.model.vehicle.VehicleType();
        sobekVehicleType.setVersion(1);
        sobekVehicleType.setLowFloor(true);
        sobekVehicleType.setLength(new BigDecimal("12.5"));
        sobekVehicleType.setWidth(new BigDecimal("2.5"));
        sobekVehicleType.setWeight(new BigDecimal("12000"));
        sobekVehicleType.setMaximumVelocity(new BigDecimal("100"));
        sobekVehicleType.setEuroClass("Euro6");
        sobekVehicleType.setFormDragCoefficient(BigDecimal.valueOf(0.4));
        sobekVehicleType.setHybridCategory(HybridCategoryEnumeration.CHARGEABLE);

        // Set deck plan ref in transient field
        DeckPlanRefStructure deckPlanRef = new DeckPlanRefStructure();
        deckPlanRef.setRef("DP:1");
        //sobekVehicleType.setDeckPlanRef(deckPlanRef);

        // When
        VehicleType netexVehicleType = mapper.mapToNetex(sobekVehicleType, context);

        // Then
        assertNotNull(netexVehicleType);
        assertEquals("1", netexVehicleType.getVersion());
        assertTrue(netexVehicleType.isLowFloor());
        assertEquals(new BigDecimal("12.5"), netexVehicleType.getLength());
        assertEquals(new BigDecimal("2.5"), netexVehicleType.getWidth());
        assertEquals(new BigDecimal("12000"), netexVehicleType.getWeight());
        assertEquals(new BigDecimal("100"), netexVehicleType.getMaximumVelocity());
        assertEquals("Euro6", netexVehicleType.getEuroClass());

        var keyList = netexVehicleType.getKeyList();
        var formDragCoefficient = keyList.getKeyValue().stream().filter(kv -> kv.getKey().equals("FormDragCoefficient")).findFirst();
        assertTrue(formDragCoefficient.isPresent(), "FormDragCoefficient key should be present");
        assertEquals("0.4", formDragCoefficient.get().getValue());

        var rollResistanceCoefficient = keyList.getKeyValue().stream().filter(kv -> kv.getKey().equals("RollResistanceCoefficient")).findFirst();
        assertFalse(rollResistanceCoefficient.isPresent(), "RollResistanceCoefficient key should not be present");

        var hybridCategory = keyList.getKeyValue().stream().filter(kv -> kv.getKey().equals("HybridCategory")).findFirst();
        assertTrue(hybridCategory.isPresent(), "HybridCategory key should be present");
        assertEquals("chargeable", hybridCategory.get().getValue());

        // Check deck plan ref
        //assertNotNull(netexVehicleType.getDeckPlanRef());
        //assertEquals("DP:1", netexVehicleType.getDeckPlanRef().getRef());
    }

    @Test
    void testBidirectionalMapping() {
        // Given
        org.rutebanken.sobek.model.vehicle.VehicleType originalSobek =
                new org.rutebanken.sobek.model.vehicle.VehicleType();
        originalSobek.setVersion(1);
        originalSobek.setLowFloor(false);
        originalSobek.setHasLiftOrRamp(true);
        originalSobek.setBoardingHeight(new BigDecimal("35.5"));
        originalSobek.setMonitored(true);

        // When - Round trip mapping
        VehicleType netex = mapper.mapToNetex(originalSobek, context);
        org.rutebanken.sobek.model.vehicle.VehicleType backToSobek =
                mapper.mapToSobek(netex, context);

        // Then
        assertEquals(originalSobek.getVersion(), backToSobek.getVersion());
        assertEquals(originalSobek.getLowFloor(), backToSobek.getLowFloor());
        assertEquals(originalSobek.getHasLiftOrRamp(), backToSobek.getHasLiftOrRamp());
        assertEquals(originalSobek.getBoardingHeight(), backToSobek.getBoardingHeight());
        assertEquals(originalSobek.getMonitored(), backToSobek.getMonitored());
    }

    @Test
    void testMapWithPassengerCapacity() {
        // Given
        VehicleType netexVehicleType = new VehicleType();
        netexVehicleType.setVersion("1");

        PassengerCapacityStructure capacity = new PassengerCapacityStructure();
        capacity.setSeatingCapacity(BigInteger.valueOf(40));
        capacity.setStandingCapacity(BigInteger.valueOf(20));
        capacity.setWheelchairPlaceCapacity(BigInteger.valueOf(2));
        netexVehicleType.setPassengerCapacity(capacity);

        // When
        org.rutebanken.sobek.model.vehicle.VehicleType sobekVehicleType =
                mapper.mapToSobek(netexVehicleType, context);

        // Then
        assertNotNull(sobekVehicleType.getPassengerCapacity());
        assertEquals(BigInteger.valueOf(40), sobekVehicleType.getPassengerCapacity().getSeatingCapacity());
        assertEquals(BigInteger.valueOf(20), sobekVehicleType.getPassengerCapacity().getStandingCapacity());
        assertEquals(BigInteger.valueOf(2), sobekVehicleType.getPassengerCapacity().getWheelchairPlaceCapacity());
    }

}