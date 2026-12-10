package com.sdl.dxa.modules.smarttarget;

import com.sdl.dxa.modules.smarttarget.markup.TrackingMarkupDecorator;
import com.sdl.webapp.common.markup.MarkupDecoratorRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

import jakarta.annotation.PostConstruct;

@Slf4j
@Configuration
@ComponentScan("com.sdl.dxa.modules.smarttarget")
public class SmartTargetInitializer {

    private final MarkupDecoratorRegistry markupDecoratorRegistry;

    private final TrackingMarkupDecorator trackingMarkupDecorator;

    @Autowired
    public SmartTargetInitializer(MarkupDecoratorRegistry markupDecoratorRegistry,
                                  TrackingMarkupDecorator trackingMarkupDecorator) {
        this.markupDecoratorRegistry = markupDecoratorRegistry;
        this.trackingMarkupDecorator = trackingMarkupDecorator;
    }

    @PostConstruct
    public void init() {
        markupDecoratorRegistry.registerDecorator("Entity", trackingMarkupDecorator);
        markupDecoratorRegistry.registerDecorator("Entities", trackingMarkupDecorator);
    }
}
