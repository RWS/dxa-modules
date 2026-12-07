package com.sdl.dxa.modules.dd;

import com.fasterxml.jackson.annotation.JsonInclude;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.core.json.JsonReadFeature;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.util.StdDateFormat;
import tools.jackson.datatype.joda.JodaModule;
import com.sdl.webapp.common.api.mapping.views.AbstractModuleInitializer;
import com.sdl.webapp.common.api.mapping.views.ModuleInfo;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.ViewResolver;
import org.springframework.web.servlet.view.InternalResourceViewResolver;
import org.springframework.web.servlet.view.JstlView;

/**
 * DXA Initializer for Dynamic Documentation module.
 */
@Configuration
@ComponentScan(value = "com.sdl.dxa.modules.dd")
public class DDModuleInitializer {

    public static final String DYNAMIC_DOCUMENTATION = "DynamicDocumentation";

    @Component
    @ModuleInfo(name = "Dynamic Documentation module", areaName = "Ish", description = "Dynamic Documentation DXA module which contains basic views")
    public static class IshViewModuleInitializer extends AbstractModuleInitializer {
        @Override
        protected String getAreaName() {
            return DYNAMIC_DOCUMENTATION;
        }
    }

    /**
     * Custom view resolver.
     * Overwrites the default ViewResolver of DXA.
     *
     * @return The view resolver.
     */
    /*
    @Bean
    public ViewResolver viewResolver() {
        InternalResourceViewResolver viewResolver = new InternalResourceViewResolver();
        viewResolver.setViewClass(JstlView.class);
        viewResolver.setPrefix("/DynamicDocumentation/Views/");
        viewResolver.setSuffix(".jsp");
        viewResolver.setOrder(Ordered.LOWEST_PRECEDENCE);
        return viewResolver;
    }
    */

    @Bean
    public JsonMapper objectMapper() {
        return JsonMapper.builder()
                .enable(JsonReadFeature.ALLOW_SINGLE_QUOTES)
                .addModule(new JodaModule())
                .defaultDateFormat(new StdDateFormat())
                .configure(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS, false)
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
                .changeDefaultPropertyInclusion(incl -> incl.withValueInclusion(JsonInclude.Include.NON_ABSENT))
                .changeDefaultPropertyInclusion(incl -> incl.withContentInclusion(JsonInclude.Include.NON_ABSENT))
                .build();
    }
}
