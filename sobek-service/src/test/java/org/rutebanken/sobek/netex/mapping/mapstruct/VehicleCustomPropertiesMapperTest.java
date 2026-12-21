package org.rutebanken.sobek.netex.mapping.mapstruct;

import org.entur.netex2.model.KeyListStructure;
import org.entur.netex2.model.KeyValueStructure;
import org.entur.netex2.model.Vehicle;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.rutebanken.sobek.model.vehicle.LifecycleStatusEnumeration;
import org.rutebanken.sobek.netex.id.NetexIdHelper;
import org.rutebanken.sobek.netex.id.ValidPrefixList;
import org.rutebanken.sobek.netex.mapping.NetexMappingException;
import org.rutebanken.sobek.netex.mapping.context.MappingContext;
import org.rutebanken.sobek.repository.reference.ReferenceResolver;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** The custom properties of a vehicle are fields in Sobek and key values in NeTEx, and never key values in Sobek. */
@SpringBootTest
class VehicleCustomPropertiesMapperTest {

    private static final java.util.List<String> KEYS = java.util.List.of("LifecycleStatus", "MMSI", "Phone");

    @Autowired
    private VehicleMapper mapper;
    @Autowired
    private MappingContext context;
    @Autowired
    private KeyListStructureMapper keyListStructureMapper;
    @Autowired
    private NetexIdHelper netexIdHelper;
    @Autowired
    private ValidPrefixList validPrefixList;
    @Autowired
    private DataManagedObjectStructureMapper dataManagedObjectStructureMapper;
    @Autowired
    private OwnedEntityMapper ownedEntityMapper;

    // The mapping context is shared by the tests of the module: put back what this test changes
    private ReferenceResolver originalReferenceResolver;
    private String originalDataOwnerRef;

    @BeforeEach
    void setUp() {
        originalReferenceResolver = context.getReferenceResolver();
        originalDataOwnerRef = context.getDataOwnerRef();
        context.setKeyListStructureMapper(keyListStructureMapper);
        context.setNetexIdHelper(netexIdHelper);
        context.setValidPrefixList(validPrefixList);
        context.setDataManagedObjectStructureMapper(dataManagedObjectStructureMapper);
        context.setOwnedEntityMapper(ownedEntityMapper);
        context.setDataOwnerRef("NOG:Authority:1");
    }

    @AfterEach
    void restoreContext() {
        context.setReferenceResolver(originalReferenceResolver);
        context.setDataOwnerRef(originalDataOwnerRef);
    }

    @Test
    void importReadsCustomPropertiesAndKeepsNoKeyValueOfThem() {
        Vehicle netex = new Vehicle().withId("NMR:Vehicle:1").withVersion("1").withKeyList(new KeyListStructure().withKeyValue(
                new KeyValueStructure().withKey("LifecycleStatus").withValue("Destroyed"),
                new KeyValueStructure().withKey("MMSI").withValue("257123450"),
                new KeyValueStructure().withKey("Phone").withValue("+4712345678"),
                new KeyValueStructure().withKey("colour").withValue("red")));

        var sobek = mapper.mapToSobek(netex, context);

        assertEquals(LifecycleStatusEnumeration.DESTROYED, sobek.getLifecycleStatus());
        assertEquals("257123450", sobek.getMmsi());
        assertEquals("+4712345678", sobek.getPhone());
    }

    @Test
    void exportWritesCustomPropertiesAsKeyValues() {
        var sobek = new org.rutebanken.sobek.model.vehicle.Vehicle();
        sobek.setNetexId("NMR:Vehicle:1");
        sobek.setLifecycleStatus(LifecycleStatusEnumeration.INACTIVE);
        sobek.setMmsi("257123450");
        sobek.setPhone("+4712345678");

        Map<String, String> keys = keyValues(mapper.mapToNetex(sobek, context));

        assertEquals("Inactive", keys.get("LifecycleStatus"));
        assertEquals("257123450", keys.get("MMSI"));
        assertEquals("+4712345678", keys.get("Phone"));
    }

    @Test
    void allThreeLifecycleStatusValuesRoundTrip() {
        for (var status : LifecycleStatusEnumeration.values()) {
            var sobek = new org.rutebanken.sobek.model.vehicle.Vehicle();
            sobek.setNetexId("NMR:Vehicle:1");
            sobek.setLifecycleStatus(status);

            Vehicle netex = mapper.mapToNetex(sobek, context);
            netex.withVersion("1");

            assertEquals(status, mapper.mapToSobek(netex, context).getLifecycleStatus());
        }
        assertEquals("Active", LifecycleStatusEnumeration.ACTIVE.value());
        assertEquals("Destroyed", LifecycleStatusEnumeration.DESTROYED.value());
    }

    @Test
    void exportWithoutCustomPropertiesHasNoCustomKeys() {
        var sobek = new org.rutebanken.sobek.model.vehicle.Vehicle();
        sobek.setNetexId("NMR:Vehicle:1");

        Vehicle netex = mapper.mapToNetex(sobek, context);

        Map<String, String> keys = netex.getKeyList() == null ? Map.of() : keyValues(netex);
        KEYS.forEach(key -> assertFalse(keys.containsKey(key), key));
    }

    @Test
    void staleKeyValuesAreNotExportedTwice() {
        var sobek = new org.rutebanken.sobek.model.vehicle.Vehicle();
        sobek.setNetexId("NMR:Vehicle:1");
        sobek.setPhone("+4712345678");
        sobek.addKeyValue("Phone", "stale");
        sobek.addKeyValue("colour", "red");

        Vehicle netex = mapper.mapToNetex(sobek, context);

        assertEquals(1, netex.getKeyList().getKeyValue().stream().filter(kv -> kv.getKey().equals("Phone")).count());
        assertEquals("+4712345678", keyValues(netex).get("Phone"));
        assertEquals("red", keyValues(netex).get("colour"));
    }

    @Test
    void invalidLifecycleStatusFailsAndNamesTheKeyAndValue() {
        Vehicle netex = new Vehicle().withId("NMR:Vehicle:1").withVersion("1").withKeyList(new KeyListStructure()
                .withKeyValue(new KeyValueStructure().withKey("LifecycleStatus").withValue("Foo")));

        var error = assertThrows(NetexMappingException.class, () -> mapper.mapToSobek(netex, context));

        assertTrue(error.getMessage().contains("LifecycleStatus") && error.getMessage().contains("'Foo'")
                && error.getMessage().contains("NMR:Vehicle:1"), error.getMessage());
    }

    private static Map<String, String> keyValues(Vehicle netex) {
        Map<String, String> map = new HashMap<>();
        netex.getKeyList().getKeyValue().forEach(kv -> assertNull(map.put(kv.getKey(), kv.getValue()), "Key twice: " + kv.getKey()));
        return map;
    }
}
