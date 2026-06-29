package com.canfin.authservice.config;

import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.util.Locale;

@Configuration
public class MessageConfig {

    @Bean
    public MessageSource messageSource() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasename("messages_en");
        source.setDefaultEncoding("UTF-8");
        return source;
    }

    @Bean
    public MessageService messageService(MessageSource messageSource) {
        return new MessageService(messageSource);
    }

    public static class MessageService {

        private final MessageSource messageSource;

        public MessageService(MessageSource messageSource) {
            this.messageSource = messageSource;
        }

        public String get(String key, Object... args) {
            return messageSource.getMessage(key, args, Locale.ENGLISH);
        }
    }
}
