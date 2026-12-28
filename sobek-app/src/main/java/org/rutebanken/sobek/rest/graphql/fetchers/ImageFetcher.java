package org.rutebanken.sobek.rest.graphql.fetchers;

import graphql.schema.DataFetcher;
import graphql.schema.DataFetchingEnvironment;
import org.rutebanken.sobek.auth.AuthorizationService;
import org.rutebanken.sobek.model.image.Image;
import org.rutebanken.sobek.repository.ImageRepository;
import org.rutebanken.sobek.rest.graphql.helpers.FilterHelper;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.Map;

import static org.rutebanken.sobek.rest.graphql.GraphQLNames.DEFAULT_PAGE_VALUE;
import static org.rutebanken.sobek.rest.graphql.GraphQLNames.DEFAULT_SIZE_VALUE;
import static org.rutebanken.sobek.rest.graphql.GraphQLNames.FILTER;
import static org.rutebanken.sobek.rest.graphql.GraphQLNames.PAGE;
import static org.rutebanken.sobek.rest.graphql.GraphQLNames.SIZE;

@Service
public class ImageFetcher implements DataFetcher<Map<String, Object>> {

    private final ImageRepository imageRepository;
    private final AuthorizationService authorizationService;

    public ImageFetcher(ImageRepository imageRepository, AuthorizationService authorizationService) {
        this.imageRepository = imageRepository;
        this.authorizationService = authorizationService;
    }

    @Override
    public Map<String, Object> get(DataFetchingEnvironment env) {
        int page = env.getArgumentOrDefault(PAGE, DEFAULT_PAGE_VALUE);
        int size = env.getArgumentOrDefault(SIZE, DEFAULT_SIZE_VALUE);

        Map<String, Object> filter = env.getArgument(FILTER);
        String dataOwnerRef = FilterHelper.getDataOwnerRefFromFilter(filter);

        verifyCanView(dataOwnerRef);

        var result = imageRepository.findCurrentFiltered(dataOwnerRef,
                FilterHelper.getNetexIdsFromFilter(filter),
                FilterHelper.getImageTypeRefFromFilter(filter),
                PageRequest.of(page, size));
        return PageResult.from(result, page, size);
    }

    /** The image of an organisation if it has one, else the shared image, else null. */
    public Image usedImage(String imageTypeRef, String dataOwnerRef) {
        verifyCanView(dataOwnerRef);
        if (!Image.SHARED.equals(dataOwnerRef)) {
            var own = imageRepository.findCurrent(imageTypeRef, dataOwnerRef);
            if (own.isPresent()) {
                return own.get();
            }
        }
        return imageRepository.findCurrent(imageTypeRef, Image.SHARED).orElse(null);
    }

    // The shared images can be seen by everyone
    private void verifyCanView(String dataOwnerRef) {
        if (!Image.SHARED.equals(dataOwnerRef)) {
            authorizationService.verifyCanViewDataOwner(dataOwnerRef);
        }
    }
}
