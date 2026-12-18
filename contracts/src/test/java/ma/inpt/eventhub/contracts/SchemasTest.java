package ma.inpt.eventhub.contracts;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SchemasTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void everyMessageTypeHasAWellFormedSchema() throws IOException {
        assertEquals(10, MessageTypes.ALL.size());
        for (String type : MessageTypes.ALL) {
            try (InputStream in = MessageTypes.class.getResourceAsStream(MessageTypes.schemaPath(type))) {
                assertNotNull(in, "missing schema for " + type);
                JsonNode schema = MAPPER.readTree(in);
                assertEquals(type, schema.at("/properties/messageType/const").asText(), type);
                assertEquals(MessageTypes.SCHEMA_VERSION, schema.at("/properties/schemaVersion/const").asInt(), type);
                assertEquals("uuid", schema.at("/properties/eventId/format").asText(), type);
                assertEquals("date-time", schema.at("/properties/occurredAt/format").asText(), type);

                List<String> required = new ArrayList<>();
                schema.get("required").forEach(n -> required.add(n.asText()));
                assertTrue(required.containsAll(List.of("messageType", "schemaVersion", "eventId", "occurredAt")), type);
                // every required field is declared
                for (String field : required) {
                    assertTrue(schema.get("properties").has(field), type + " declares " + field);
                }
            }
        }
    }
}
