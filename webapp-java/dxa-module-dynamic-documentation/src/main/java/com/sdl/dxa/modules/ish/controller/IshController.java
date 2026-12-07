package com.sdl.dxa.modules.ish.controller;

import tools.jackson.core.json.JsonReadFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import com.google.common.base.Strings;
import com.google.common.collect.Lists;
import com.sdl.dxa.common.ClaimValues;
import com.sdl.dxa.modules.ish.exception.IshServiceException;
import com.sdl.dxa.modules.ish.model.Publication;
import com.sdl.dxa.modules.ish.services.ConditionService;
import com.sdl.dxa.modules.ish.services.PageService;
import com.sdl.dxa.modules.ish.services.PublicationService;
import com.sdl.dxa.modules.ish.services.TocService;
import com.sdl.dxa.modules.ish.services.TridionDocsContentService;
import com.sdl.dxa.modules.ish.utils.ConditionUtil;
import com.sdl.dxa.performance.Performance;
import com.sdl.webapp.common.api.WebRequestContext;
import com.sdl.webapp.common.api.content.ContentProviderException;
import com.sdl.webapp.common.api.content.Dxa22ContentProvider;
import com.sdl.webapp.common.api.content.StaticContentItem;
import com.sdl.webapp.common.api.formats.DataFormatter;
import com.sdl.webapp.common.api.localization.Localization;
import com.sdl.webapp.common.api.model.PageModel;
import com.sdl.webapp.common.api.model.entity.SitemapItem;
import com.sdl.webapp.common.controller.exception.BadRequestException;
import com.sdl.webapp.common.controller.exception.DocsExceptionHandler;
import com.sdl.webapp.common.controller.exception.NotFoundException;
import com.sdl.webapp.common.exceptions.DxaItemNotFoundException;
import com.sdl.webapp.common.impl.model.ErrorMessage;
import com.sdl.webapp.common.util.MimeUtils;
import com.tridion.meta.Item;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.io.IOUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.ModelAndView;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.sdl.webapp.common.api.serialization.json.filter.IgnoreByNameInRequestFilter.ignoreByName;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static org.springframework.web.bind.annotation.RequestMethod.GET;
import static org.springframework.web.bind.annotation.RequestMethod.POST;

/**
 * Controller for Ish Module.
 */
@Slf4j
@Controller
@Profile("dxa.docs.enabled")
public class IshController {
    @Autowired
    private WebRequestContext webRequestContext;

    @Autowired
    private DataFormatter dataFormatters;

    @Autowired
    private PublicationService publicationService;

    @Autowired
    private DocsExceptionHandler exceptionHandler;

    @Autowired
    private TocService tocService;

    @Autowired
    private TridionDocsContentService tridionDocsContentService;

    @Autowired
    private ConditionService conditionService;

    @Autowired
    private PageService pageService;

    @Autowired
    private Dxa22ContentProvider contentProvider;

    //Don't use an @Autowired objectmapper here, we need to change some configuration.
    private final ObjectMapper objectMapper = JsonMapper.builder()
            .enable(JsonReadFeature.ALLOW_SINGLE_QUOTES)
            .build();


    /**
     * Get page model using the json format.
     *
     * @param publicationId Publication id
     * @param pageId        Page id
     * @param conditions    String representing conditions
     * @param request       Http request
     * @param response      Http response
     * @return Page model using the json format.
     * @throws ContentProviderException if page model cannot be fetched
     * @throws IOException if page model cannot be fetched
     */
    @RequestMapping(method = {GET, POST}, value = "/api/page/{publicationId}/{pageId}/**",
            produces = {APPLICATION_JSON_VALUE})
    public ModelAndView getPage(@PathVariable("publicationId") Integer publicationId,
                                @PathVariable("pageId") Integer pageId,
                                @RequestParam(value = "conditions", defaultValue = "") String conditions,
                                final HttpServletRequest request,
                                final HttpServletResponse response) throws ContentProviderException, IOException {
        try (Performance perf = new Performance(1_000L, "getPage")) {
            setConditions(publicationId, conditions);
            final Localization localization = webRequestContext.getLocalization();
            publicationService.checkPublicationOnline(publicationId, localization);
            PageModel page = (PageModel) pageService.getPage(pageId, localization);
            if (page == null) {
                response.setStatus(NOT_FOUND.value());
                throw new BadRequestException(String.format("Item '%s' not found for Localization '%s'", pageId, localization.getId()), null);
            }
            return dataFormatters.view(page);
        }
    }

    /**
     * Get binary data.
     *
     * @param response HTTP Response object
     * @param publicationId Publication id
     * @param binaryId      Binary id
     * @throws ContentProviderException if page model cannot be fetched
     * @throws IOException if there is wrong input output
     */
    @RequestMapping(method = GET, value = "/binary/{publicationId}/{binaryId}/**", produces = MediaType.ALL_VALUE)
    @ResponseBody
    public void getBinaryResource(HttpServletResponse response,
                                  @PathVariable("publicationId") String publicationId,
                                  @PathVariable("binaryId") String binaryId) throws ContentProviderException, BadRequestException, NotFoundException, IOException {
        int publicationIdInt = -1;
        try {
            publicationIdInt = Integer.parseInt(publicationId);
        } catch (NumberFormatException ex) {
            throw new BadRequestException("Invalid request parameter, no required publicationId: " + publicationId, ex);
        }
        int binaryIdInt = -1;
        try {
            binaryIdInt = Integer.parseInt(binaryId);
        } catch (NumberFormatException ex) {
            throw new BadRequestException("Invalid request parameter, no required binaryId: " + binaryId, ex);
        }
        publicationService.checkPublicationOnline(publicationIdInt, webRequestContext.getLocalization());
        try (Performance perf = new Performance(1_000L, "getBinaryResource");
             ServletServerHttpResponse res = new ServletServerHttpResponse(response)) {
            Localization localization = webRequestContext.getLocalization();
            StaticContentItem content = contentProvider.getStaticContent(binaryIdInt, localization);
            String mimeType = MimeUtils.getMimeType("file" + content.getContentType());
            response.setHeader("content-type", mimeType);

            try (final InputStream in = content.getContent();
                 final OutputStream out = res.getBody()) {
                IOUtils.copy(in, out);
            }
        }
    }

    /**
     * Get list of publications using the json format.
     *
     * @return Publications list using the json format.
     * @throws IshServiceException if publications cannot be fetched
     */
    @RequestMapping(method = GET, value = "/api/publications", produces = {APPLICATION_JSON_VALUE})
    @ResponseBody
    public List<Publication> getPublicationList() throws IshServiceException {
        try(Performance perf = new Performance(1_000L, "getPublicationList")) {
            return publicationService.getPublicationList(webRequestContext.getLocalization());
        }
    }

    @RequestMapping(method = {GET, POST}, value = "/api/toc/{publicationId}", produces = {APPLICATION_JSON_VALUE})
    @ResponseBody
    public Collection<SitemapItem> getRootToc(@PathVariable("publicationId") Integer publicationId,
                                              @RequestParam(value = "conditions", defaultValue = "") String conditions,
                                              HttpServletRequest request) throws ContentProviderException, NotFoundException, IOException {
        try(Performance perf = new Performance(1_000L, "getRootToc")) {
            setConditions(publicationId, conditions);
            publicationService.checkPublicationOnline(publicationId, webRequestContext.getLocalization());
            ignoreByName(request, "XpmMetadata", "XpmPropertyMetadata");
            return tocService.getToc(publicationId, null, false, 1, conditions, webRequestContext);
        }
    }

    @RequestMapping(method = {GET, POST}, value = "/api/toc/{publicationId}/{sitemapItemId}", produces = {APPLICATION_JSON_VALUE})
    @ResponseBody
    public Collection<SitemapItem> getToc(@PathVariable("publicationId") Integer publicationId,
                                          @PathVariable("sitemapItemId") String sitemapItemId,
                                          @RequestParam(value = "includeAncestors", required = false,  defaultValue = "false") boolean includeAncestors,
                                          @RequestParam(value = "conditions", defaultValue = "") String conditions,
                                          HttpServletRequest request) throws ContentProviderException, IOException {
        try(Performance perf = new Performance(1_000L, "getToc")) {
            setConditions(publicationId, conditions);
            publicationService.checkPublicationOnline(publicationId, webRequestContext.getLocalization());
            ignoreByName(request, "XpmMetadata", "XpmPropertyMetadata");
            return tocService.getToc(publicationId, sitemapItemId, includeAncestors, 1, conditions, webRequestContext);
        }
    }

    @RequestMapping(method = GET, value = "/api/conditions/{publicationId:[\\d]+}", produces = {APPLICATION_JSON_VALUE})
    @ResponseBody
    public String getPublicationConditions(@PathVariable("publicationId") Integer publicationId) {
        try(Performance perf = new Performance(1_000L, "getPublicationConditions")) {
            return conditionService.getConditions(publicationId, webRequestContext.getLocalization());
        }
    }

    /** * Get page model using the json format by given criteria.
     * As a criteria you may use any metadata field with given value.
     * It looks for page in given publication which meets criteria
     *
     * @param publicationId target Publication id where we have to fetch Page Id (aka topic id)
     * @param ishFieldValue Value of meta field 'ishlogicalref.object.id'
     *                      which is reference number of topic. This reference is common for a topic,
     *                      which is used in different publications
     * @return Integer pageId of a topic in target publication
     * @throws ContentProviderException if topic cannot be fetched
     */
    @RequestMapping(method = {GET, POST},
            value = "/api/pageIdByReference/{publicationId}/{ishFieldValue}",
            produces = {APPLICATION_JSON_VALUE})
    @ResponseBody
    @Cacheable(value = "ish", key = "{ #publicationId, #ishFieldValue }")
    public Item getTopicIdInTargetPublication(@PathVariable("publicationId") Integer publicationId,
                                              @PathVariable("ishFieldValue") String ishFieldValue)
            throws ContentProviderException, NotFoundException, BadRequestException {
        try(Performance perf = new Performance(1_000L, "getTopicIdInTargetPublication")) {
            publicationService.checkPublicationOnline(publicationId, webRequestContext.getLocalization());
            if (Strings.isNullOrEmpty(ishFieldValue)) {
                throw new BadRequestException("Unable to use empty 'ishlogicalref.object.id' value as a search criteria", null);
            }
            return tridionDocsContentService.getPageIdByIshLogicalReference(publicationId, ishFieldValue);
        }
    }

    @ExceptionHandler(value = Exception.class)
    @ResponseBody
    ResponseEntity<ErrorMessage> handleException(Exception ex) {
        ErrorMessage message = exceptionHandler.handleException(ex);
        return new ResponseEntity(message, message.getHttpStatus());
    }

    private void setConditions(Integer publicationId, String conditions) throws IOException, DxaItemNotFoundException {
        Map<String, List> mergedConditions = null;
        if (!conditions.isEmpty()) {
            mergedConditions = getMergedConditions(conditions, publicationId);
        }
        ConditionUtil.addConditions(ClaimValues.ISH_CONDITIONS_MERGED, mergedConditions);
    }

    private Map<String, List> getMergedConditions(String conditions, int publicationId) throws IOException {
        if (conditions == null) {
            return null;
        }
        Map conditionsMap = objectMapper.readValue(conditions, Map.class);
        Map<Object, Object> userConditions = (Map)conditionsMap.get("userConditions");
        Map<String, List> result = new HashMap<>();

        if (userConditions == null || userConditions.isEmpty()) {
            return result;
        }
        try {
            Localization localization = webRequestContext.getLocalization();
            Map<String, Map> systemConditions = conditionService.getObjectConditions(publicationId, localization);
            for (Map.Entry<String, Map> entry : systemConditions.entrySet()) {
                Object[] values = (Object[]) entry.getValue().get("values");
                if (values == null) {
                    result.put(entry.getKey(), null);
                } else {
                    result.put(entry.getKey(), Arrays.asList(values));
                }
            }
            //Overwrite system conditions with the userconditions:
            for (Map.Entry entry : userConditions.entrySet()) {
                String key = String.valueOf(entry.getKey());
                Object value = entry.getValue();
                if (value == null) {
                    result.put(key, null);
                } else {
                    if (List.class.isAssignableFrom(value.getClass())) {
                        result.put(key, Lists.newArrayList((List) value));
                    } else {
                        result.put(key, Collections.singletonList(value));
                    }
                }
            }
        } catch (Exception ex) {
            log.error("Could not merge conditions " + conditions + " for pub " + publicationId, ex);
        }
        return result;
    }
}
