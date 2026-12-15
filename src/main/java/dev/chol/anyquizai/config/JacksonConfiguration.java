package dev.chol.anyquizai.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.datatype.hibernate7.Hibernate7Module;

@Configuration(proxyBeanMethods = false)
public class JacksonConfiguration {
    @Bean
    public Hibernate7Module hibernate7Module() {
        return new Hibernate7Module()
                .configure(Hibernate7Module.Feature.SERIALIZE_IDENTIFIER_FOR_LAZY_NOT_LOADED_OBJECTS, true);
    }
}
