package com.horizon.Cosplayforge.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SuperFreteOpcao (
        Integer id,
        String name,
        BigDecimal price,
        @JsonProperty("delivery_time") Integer deliveryTime,
        @JsonProperty("has_errors") Boolean hasErrors
) {

    public boolean valida(){
        return !Boolean.TRUE.equals(hasErrors) && price != null;
    }

}
