package org.rutebanken.sobek.netex.mapping.mapstruct;

import org.entur.netex2.model.KeyListStructure;
import org.entur.netex2.model.KeyValueStructure;
import org.entur.netex2.model.PassengerCapacityStructure;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.rutebanken.sobek.model.vehicle.PassengerCapacity;
import org.rutebanken.sobek.netex.id.NetexIdHelper;
import org.rutebanken.sobek.netex.id.ValidPrefixList;
import org.rutebanken.sobek.netex.mapping.NetexMappingException;
import org.rutebanken.sobek.netex.mapping.context.MappingContext;
import org.rutebanken.sobek.repository.reference.ReferenceResolver;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigInteger;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** The custom properties of a passenger capacity are fields in Sobek and key values in NeTEx, and never key values in Sobek. */
@SpringBootTest
class PassengerCapacityCustomPropertiesMapperTest {

    @Autowired
    private PassengerCapacityMapper mapper;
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
    void importReadsMaximumCapacity() {
        PassengerCapacityStructure netex = new PassengerCapacityStructure().withId("NMR:PassengerCapacity:1").withVersion("1")
                .withKeyList(new KeyListStructure().withKeyValue(
                        new KeyValueStructure().withKey("MaximumCapacity").withValue("80"),
                        new KeyValueStructure().withKey("colour").withValue("red")));

        var sobek = mapper.mapPassengerCapacityToSobek(netex, context);

        assertEquals(BigInteger.valueOf(80), sobek.getMaximumCapacity());
    }

    @Test
    void exportWritesMaximumCapacityAsKeyValue() {
        var sobek = new PassengerCapacity();
        sobek.setNetexId("NMR:PassengerCapacity:1");
        sobek.setMaximumCapacity(BigInteger.valueOf(80));

        Map<String, String> keys = keyValues(mapper.mapPassengerCapacityToNetex(sobek, context));

        assertEquals("80", keys.get("MaximumCapacity"));
    }

    @Test
    void exportWithoutMaximumCapacityHasNoKey() {
        var sobek = new PassengerCapacity();
        sobek.setNetexId("NMR:PassengerCapacity:1");
        sobek.setTotalCapacity(BigInteger.valueOf(50));

        PassengerCapacityStructure netex = mapper.mapPassengerCapacityToNetex(sobek, context);

        assertTrue(netex.getKeyList() == null || !keyValues(netex).containsKey("MaximumCapacity"));
    }

    @Test
    void staleKeyValueIsNotExportedTwice() {
        var sobek = new PassengerCapacity();
        sobek.setNetexId("NMR:PassengerCapacity:1");
        sobek.setMaximumCapacity(BigInteger.valueOf(80));
        sobek.addKeyValue("MaximumCapacity", "stale");
        sobek.addKeyValue("colour", "red");

        PassengerCapacityStructure netex = mapper.mapPassengerCapacityToNetex(sobek, context);

        assertEquals(1, netex.getKeyList().getKeyValue().stream().filter(kv -> kv.getKey().equals("MaximumCapacity")).count());
        assertEquals("80", keyValues(netex).get("MaximumCapacity"));
        assertEquals("red", keyValues(netex).get("colour"));
    }

    @Test
    void invalidMaximumCapacityFailsAndNamesTheKeyAndValue() {
        PassengerCapacityStructure netex = new PassengerCapacityStructure().withId("NMR:PassengerCapacity:1").withVersion("1")
                .withKeyList(new KeyListStructure().withKeyValue(new KeyValueStructure().withKey("MaximumCapacity").withValue("abc")));

        var error = assertThrows(NetexMappingException.class, () -> mapper.mapPassengerCapacityToSobek(netex, context));

        assertTrue(error.getMessage().contains("MaximumCapacity") && error.getMessage().contains("'abc'")
                && error.getMessage().contains("NMR:PassengerCapacity:1"), error.getMessage());
    }

    private static Map<String, String> keyValues(PassengerCapacityStructure netex) {
        Map<String, String> map = new HashMap<>();
        netex.getKeyList().getKeyValue().forEach(kv -> assertNull(map.put(kv.getKey(), kv.getValue()), "Key twice: " + kv.getKey()));
        return map;
    }
}
