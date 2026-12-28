package org.rutebanken.sobek.rest.graphql.fetchers;

import graphql.schema.DataFetcher;
import graphql.schema.DataFetchingEnvironment;
import org.rutebanken.sobek.repository.ImageTypeRepository;
import org.rutebanken.sobek.rest.graphql.helpers.FilterHelper;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.Map;

import static org.rutebanken.sobek.rest.graphql.GraphQLNames.DEFAULT_PAGE_VALUE;
import static org.rutebanken.sobek.rest.graphql.GraphQLNames.DEFAULT_SIZE_VALUE;
import static org.rutebanken.sobek.rest.graphql.GraphQLNames.FILTER;
import static org.rutebanken.sobek.rest.graphql.GraphQLNames.PAGE;
import static org.rutebanken.sobek.rest.graphql.GraphQLNames.SIZE;

/**
 * The image types are shared between all organisations, so there is no authorization check.
 */
@Service
public class ImageTypeFetcher implements DataFetcher<Map<String, Object>> {

    private final ImageTypeRepository imageTypeRepository;

    public ImageTypeFetcher(ImageTypeRepository imageTypeRepository) {
        this.imageTypeRepository = imageTypeRepository;
    }

    @Override
    public Map<String, Object> get(DataFetchingEnvironment env) {
        int page = env.getArgumentOrDefault(PAGE, DEFAULT_PAGE_VALUE);
        int size = env.getArgumentOrDefault(SIZE, DEFAULT_SIZE_VALUE);

        Map<String, Object> filter = env.getArgument(FILTER);

        var result = imageTypeRepository.findCurrentFiltered(
                FilterHelper.getNetexIdsFromFilter(filter),
                FilterHelper.getCodeFromFilter(filter),
                FilterHelper.getNameFromFilter(filter),
                PageRequest.of(page, size));
        return PageResult.from(result, page, size);
    }
}
