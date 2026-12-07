package com.sdl.dxa.modules.search.provider.implementation;

import com.sdl.dxa.modules.search.model.SearchItem;
import com.sdl.dxa.modules.search.model.SearchQuery;
import com.sdl.webapp.common.api.localization.Localization;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.cloudsearchdomain.CloudSearchDomainClient;
import software.amazon.awssdk.services.cloudsearchdomain.model.Hit;
import software.amazon.awssdk.services.cloudsearchdomain.model.SearchRequest;
import software.amazon.awssdk.services.cloudsearchdomain.model.SearchResponse;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.apache.commons.lang3.StringUtils.isEmpty;

@Component
@Primary
@Profile("search.aws")
public class AwsCloudSearchProvider extends AbstractSearchProvider {

    private static final Logger LOG = LoggerFactory.getLogger(AwsCloudSearchProvider.class);

    private static final String HIGHLIGHT_SETTINGS = "{\n" +
            "\t\"title\": {\n" +
            "\t\t\"format\": \"text\",\n" +
            "\t\t\"max_phrases\": 5,\n" +
            "\t\t\"pre_tag\": \"*\",\n" +
            "\t\t\"post_tag\": \"*\"\n" +
            "\t},\n" +
            "\t\"body\": {\n" +
            "\t\t\"format\": \"text\",\n" +
            "\t\t\"max_phrases\": 5,\n" +
            "\t\t\"pre_tag\": \"*\",\n" +
            "\t\t\"post_tag\": \"*\"\n" +
            "\t},\n" +
            "\t\"summary\": {\n" +
            "\t\t\"format\": \"text\",\n" +
            "\t\t\"max_phrases\": 5,\n" +
            "\t\t\"pre_tag\": \"*\",\n" +
            "\t\t\"post_tag\": \"*\"\n" +
            "\t}\n" +
            "}";
    private static final String QUERY_OPTIONS = "{\n" +
            "  \"fields\": [\n" +
            "    \"body\",\n" +
            "    \"summary\",\n" +
            "    \"title\"\n" +
            "  ]\n" +
            "}";

    private static final Pattern REGION_IN_HOST = Pattern.compile("\\.([a-z]{2}(?:-[a-z]+)+-\\d)\\.cloudsearch\\.amazonaws\\.com");

    @Autowired
    private AwsCredentials awsCredentials;

    /** SDK v2 clients are thread-safe and expensive to create, so they are cached per endpoint. */
    private final Map<String, CloudSearchDomainClient> clients = new ConcurrentHashMap<>();

    private static void processResults(SearchQuery searchQuery, SearchResponse result) {
        List<Hit> list = result.hits().hit();
        List<SearchItem> items = new ArrayList<>(list.size());
        for (Hit hit : list) {
            items.add(convertToSearchItem(hit));
        }

        searchQuery.setResults(items);

        searchQuery.setTotal(result.hits().found());
    }

    private static SearchRequest buildRequest(SearchQuery searchQuery, Localization localization) {
        return SearchRequest.builder()
                .query(searchQuery.getQueryDetails().getQueryText())
                .start((long) (searchQuery.getStart() - 1))
                .size((long) searchQuery.getPageSize())
                .filterQuery("publicationid:'" + localization.getId() + "'")
                .queryOptions(QUERY_OPTIONS)
                .highlight(HIGHLIGHT_SETTINGS)
                .build();
    }

    private static SearchItem convertToSearchItem(Hit hit) {
        SearchItem item = new SearchItem();
        Map<String, String> highlights = hit.highlights();

        item.setId(hit.id());
        String summary = highlights.get("summary");
        item.setSummary(isEmpty(summary) ? highlights.get("body") : summary);
        item.setTitle(highlights.get("title"));
        item.setUrl(hit.fields().get("url").get(0));

        return item;
    }

    @Override
    public void executeQuery(SearchQuery searchQuery, Localization localization) {
        SearchRequest request = buildRequest(searchQuery, localization);
        processResults(searchQuery, getClient(localization).search(request));
    }

    private CloudSearchDomainClient getClient(Localization localization) {
        return clients.computeIfAbsent(getServiceUrl(localization), this::createClient);
    }

    private CloudSearchDomainClient createClient(String endpoint) {
        var builder = CloudSearchDomainClient.builder()
                .credentialsProvider(StaticCredentialsProvider.create(awsCredentials))
                .endpointOverride(URI.create(endpoint));
        // SDK v2 needs a signing region; CloudSearch domain endpoints embed it in the host name.
        Matcher matcher = REGION_IN_HOST.matcher(endpoint);
        if (matcher.find()) {
            builder.region(Region.of(matcher.group(1)));
        }
        return builder.build();
    }
}
