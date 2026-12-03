package com.open.spring.mvc.resume;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Stores a list (of words or of small objects) as JSON text, so it works the same on SQLite and MySQL. */
@Converter(autoApply = false)
public class JsonListConverter implements AttributeConverter<List<Object>, String> {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Override
    public String convertToDatabaseColumn(List<Object> value) {
        try {
            return JSON.writeValueAsString(value == null ? List.of() : value);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Cannot store list as JSON", e);
        }
    }

    @Override
    public List<Object> convertToEntityAttribute(String text) {
        if (text == null || text.isBlank()) {
            return new ArrayList<>();
        }
        try {
            List<Object> value = JSON.readValue(text, new TypeReference<List<Object>>() { });
            return value == null ? new ArrayList<>() : value;
        } catch (JsonProcessingException e) {
            return new ArrayList<>(); // a damaged row reads as empty instead of breaking the page
        }
    }
}
