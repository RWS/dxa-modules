package com.sdl.dxa.modules.search.serializer;

import com.sdl.webapp.common.api.model.RichText;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;

public class FlatRichTextSerializer extends ValueSerializer<RichText> {
    @Override
    public void serialize(RichText value, JsonGenerator jgen, SerializationContext context) {
        jgen.writeString(value.toString());
    }
}
