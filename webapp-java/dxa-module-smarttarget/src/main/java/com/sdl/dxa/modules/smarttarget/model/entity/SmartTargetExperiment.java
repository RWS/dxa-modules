package com.sdl.dxa.modules.smarttarget.model.entity;

import com.fasterxml.jackson.annotation.JsonProperty;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.annotation.JsonSerialize;
import com.sdl.dxa.caching.NeverCached;
import com.sdl.dxa.modules.smarttarget.model.json.ExperimentDimensionsMixin;
import com.sdl.dxa.caching.NoOutputCache;
import com.sdl.webapp.common.util.ApplicationContextHolder;
import com.tridion.smarttarget.analytics.tracking.ExperimentDimensions;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

@EqualsAndHashCode(callSuper = true)
@Data
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PRIVATE)
@NoOutputCache
@NeverCached
public class SmartTargetExperiment extends SmartTargetPromotion {

    @JsonProperty("ExperimentDimensions")
    @JsonSerialize(using = ExperimentDimensionsSerializer.class)
    private ExperimentDimensions experimentDimensions;

    private static class ExperimentDimensionsSerializer extends ValueSerializer<ExperimentDimensions> {

        // Jackson 3 mappers are immutable, so the mixin cannot be added to the shared bean at startup.
        // Derive (once) a mapper from the shared bean that has the mixin applied.
        private static volatile ObjectMapper mapperWithMixin;

        private static ObjectMapper getMapper() {
            ObjectMapper result = mapperWithMixin;
            if (result == null) {
                synchronized (ExperimentDimensionsSerializer.class) {
                    result = mapperWithMixin;
                    if (result == null) {
                        result = ApplicationContextHolder.getContext().getBean(ObjectMapper.class)
                                .rebuild()
                                .addMixIn(ExperimentDimensions.class, ExperimentDimensionsMixin.class)
                                .build();
                        mapperWithMixin = result;
                    }
                }
            }
            return result;
        }

        @Override
        public void serialize(ExperimentDimensions value, JsonGenerator jgen, SerializationContext context) {
            getMapper().writeValue(jgen, value);
        }
    }
}
