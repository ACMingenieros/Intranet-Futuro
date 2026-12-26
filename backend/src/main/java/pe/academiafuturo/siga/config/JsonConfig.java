package pe.academiafuturo.siga.config;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class JsonConfig {
    /** Una lista con huecos ([null]) se rechaza con un 400 claro en lugar de fallar a mitad de una operación. */
    @Bean
    JsonMapperBuilderCustomizer sinNulosEnListas() {
        return builder -> builder.changeDefaultNullHandling(
                nulos -> nulos.withOverrides(JsonSetter.Value.forContentNulls(Nulls.FAIL)));
    }
}
