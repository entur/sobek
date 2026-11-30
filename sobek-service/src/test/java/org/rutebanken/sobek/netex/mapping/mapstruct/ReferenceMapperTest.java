package org.rutebanken.sobek.netex.mapping.mapstruct;

import org.entur.netex2.model.TrainElementTypeRefStructure;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.rutebanken.sobek.model.vehicle.TrainElement;
import org.rutebanken.sobek.netex.id.ValidPrefixList;
import org.rutebanken.sobek.netex.mapping.context.MappingContext;
import org.rutebanken.sobek.repository.reference.ReferenceResolver;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The version of a reference is the sender's numbering unless the id is one Sobek issued.
 */
class ReferenceMapperTest {

    private ReferenceResolver resolver;
    private MappingContext context;
    private final TrainElement element = new TrainElement();

    @BeforeEach
    void setUp() {
        resolver = mock(ReferenceResolver.class);
        context = mock(MappingContext.class);
        when(context.getReferenceResolver()).thenReturn(resolver);
        when(context.getValidPrefixList()).thenReturn(new ValidPrefixList("NSR", List.of("ABC")));
        when(resolver.resolve(any(), any(), eq(TrainElement.class))).thenReturn(element);
    }

    @Test
    void versionOfReferenceIsIgnoredForExternalCodespace() {
        TrainElement resolved = ReferenceMapper.resolveReference(ref("VYG:TrainElement:EL_18", "0"), TrainElement.class, context);

        assertThat(resolved).isSameAs(element);
        verify(resolver).resolve("VYG:TrainElement:EL_18", null, TrainElement.class);
    }

    @Test
    void versionOfReferenceIsIgnoredForRegisteredCodespace() {
        ReferenceMapper.resolveReference(ref("ABC:TrainElement:1", "0"), TrainElement.class, context);

        verify(resolver).resolve("ABC:TrainElement:1", null, TrainElement.class);
    }

    @Test
    void versionOfReferenceIsKeptForSobekCodespace() {
        ReferenceMapper.resolveReference(ref("NSR:TrainElement:1", "3"), TrainElement.class, context);

        verify(resolver).resolve("NSR:TrainElement:1", "3", TrainElement.class);
    }

    @Test
    void versionOfReferenceIsKeptForContractualVehicleTypeCodespace() {
        ReferenceMapper.resolveReference(ref("CVT:TrainElement:1", "3"), TrainElement.class, context);

        verify(resolver).resolve("CVT:TrainElement:1", "3", TrainElement.class);
    }

    private static TrainElementTypeRefStructure ref(String ref, String version) {
        TrainElementTypeRefStructure structure = new TrainElementTypeRefStructure();
        structure.setRef(ref);
        structure.setVersion(version);
        return structure;
    }
}
