package com.artcenter.identity.infrastructure;

import com.artcenter.identity.domain.CommissionRateItem;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.util.Collections;
import java.util.List;

/**
 * Serializes structured optional commission rate items as JSON for cross-DB compatibility (PostgreSQL & H2).
 */
@Converter
public class CommissionRateListConverter implements AttributeConverter<List<CommissionRateItem>, String> {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<List<CommissionRateItem>> LIST_TYPE = new TypeReference<>() {};

    @Override
    public String convertToDatabaseColumn(List<CommissionRateItem> attribute) {
        try {
            return MAPPER.writeValueAsString(attribute == null ? Collections.emptyList() : attribute);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Failed to serialize commission rates.", ex);
        }
    }

    @Override
    public List<CommissionRateItem> convertToEntityAttribute(String dbData) {
        if (dbData == null || dbData.isBlank()) {
            return Collections.emptyList();
        }
        try {
            return MAPPER.readValue(dbData, LIST_TYPE);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Failed to deserialize commission rates.", ex);
        }
    }
}
