package com.claimpilot.common;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

@Component
public class MessageCodec {
    private final ObjectMapper mapper;

    public MessageCodec(ObjectMapper mapper) { this.mapper = mapper; }

    public String toJson(ClaimMessage m) {
        try { return mapper.writeValueAsString(m); }
        catch (JsonProcessingException e) { throw new IllegalStateException("Cannot serialise message", e); }
    }

    public ClaimMessage fromJson(String json) {
        try { return mapper.readValue(json, ClaimMessage.class); }
        catch (JsonProcessingException e) { throw new IllegalStateException("Cannot parse message", e); }
    }
}
