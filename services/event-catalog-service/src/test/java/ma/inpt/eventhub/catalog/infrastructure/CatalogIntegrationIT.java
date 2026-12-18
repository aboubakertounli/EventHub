package ma.inpt.eventhub.catalog.infrastructure;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.inpt.eventhub.contracts.MessageTypes;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end check against real PostgreSQL and RabbitMQ (Flyway, JDBC repository, outbox, relay, security).
 * Skipped unless the infrastructure is provided, e.g.:
 * <pre>
 *   docker run -d -p 55432:5432 -e POSTGRES_USER=eventhub -e POSTGRES_PASSWORD=eventhub -e POSTGRES_DB=catalog_db postgres:16-alpine
 *   docker run -d -p 55672:5672 rabbitmq:3.13-alpine
 *   CATALOG_IT_JDBC_URL=jdbc:postgresql://localhost:55432/catalog_db CATALOG_IT_RABBIT_PORT=55672 \
 *     mvn -pl services/event-catalog-service test -Dtest=CatalogIntegrationIT
 * </pre>
 */
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "CATALOG_IT_JDBC_URL", matches = ".+")
class CatalogIntegrationIT {

    @DynamicPropertySource
    static void infrastructure(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("CATALOG_IT_JDBC_URL"));
        registry.add("spring.datasource.username", () -> env("CATALOG_IT_DB_USER", "eventhub"));
        registry.add("spring.datasource.password", () -> env("CATALOG_IT_DB_PASSWORD", "eventhub"));
        registry.add("spring.rabbitmq.host", () -> env("CATALOG_IT_RABBIT_HOST", "localhost"));
        registry.add("spring.rabbitmq.port", () -> env("CATALOG_IT_RABBIT_PORT", "5672"));
        registry.add("spring.rabbitmq.username", () -> "guest");
        registry.add("spring.rabbitmq.password", () -> "guest");
        registry.add("eventhub.outbox.poll-interval-ms", () -> "100");
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcClient jdbc;
    @Autowired RabbitTemplate rabbitTemplate;
    @Autowired RabbitAdmin rabbitAdmin;

    private static RequestPostProcessor as(String subject, String role) {
        return jwt().jwt(j -> j.subject(subject)).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private JsonNode call(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
                          int expectedStatus) throws Exception {
        String body = mvc.perform(request).andExpect(status().is(expectedStatus)).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        return body.isBlank() ? null : json.readTree(body);
    }

    @Test
    void fullLifecycleAgainstRealInfrastructure() throws Exception {
        rabbitAdmin.initialize(); // declares eventhub.events / eventhub.integration
        Queue queue = new Queue("catalog-it-" + System.nanoTime(), false, false, false);
        rabbitAdmin.declareQueue(queue);
        try {
            lifecycle(queue);
        } finally {
            rabbitAdmin.deleteQueue(queue.getName());
        }
    }

    private void lifecycle(Queue queue) throws Exception {
        rabbitAdmin.declareBinding(new Binding(queue.getName(), Binding.DestinationType.QUEUE,
                MessageTypes.EVENTS_EXCHANGE, "event.#", null));
        String city = "ItCity" + System.nanoTime();
        String startsAt = Instant.now().plus(30, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS).toString();

        // security
        call(post("/api/events").contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"x\"}"), 401);
        call(post("/api/events").with(as("someone", "ADMIN")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"x\"}"), 403);
        call(post("/api/events").with(as("org-1", "ORGANIZER")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"\"}"), 400);

        // create draft
        JsonNode created = call(post("/api/events").with(as("org-1", "ORGANIZER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"title":"Gnawa Night","description":"Live","venue":"Theatre","city":"%s","category":"music",
                         "startsAt":"%s","ticketTypes":[{"name":"Standard","priceCents":15000,"capacity":100},
                                                       {"name":"VIP","priceCents":40000,"capacity":20}]}
                        """.formatted(city, startsAt)), 201);
        String id = created.get("id").asText();
        assertEquals("DRAFT", created.get("status").asText());
        assertEquals(2, created.get("ticketTypes").size());

        // drafts are invisible to the public and to other organizers, visible to the owner
        call(get("/api/events/" + id), 404);
        call(get("/api/events/" + id).with(as("org-2", "ORGANIZER")), 404);
        call(get("/api/events/" + id).with(as("org-1", "ORGANIZER")), 200);

        // update (owner only), then submit
        call(patch("/api/events/" + id).with(as("org-2", "ORGANIZER")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Hijack\"}"), 403);
        JsonNode patched = call(patch("/api/events/" + id).with(as("org-1", "ORGANIZER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Gnawa Night 2\",\"ticketTypes\":[{\"name\":\"Standard\",\"priceCents\":12000,"
                        + "\"capacity\":150}]}"), 200);
        assertEquals("Gnawa Night 2", patched.get("title").asText());
        assertEquals(1, patched.get("ticketTypes").size());
        assertEquals(created.get("version").asLong() + 1, patched.get("version").asLong());

        assertEquals("SUBMITTED", call(post("/api/events/" + id + "/submit").with(as("org-1", "ORGANIZER")), 200)
                .get("status").asText());
        call(patch("/api/events/" + id).with(as("org-1", "ORGANIZER")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"too late\"}"), 409);
        call(get("/api/events").param("city", city), 200); // not published yet
        assertEquals(0, call(get("/api/events").param("city", city), 200).size());

        // admin approval publishes and writes EventPublished to the outbox -> relay -> RabbitMQ
        call(post("/api/admin/events/" + id + "/decision").with(as("org-1", "ORGANIZER"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"decision\":\"APPROVE\"}"), 403);
        JsonNode decision = call(post("/api/admin/events/" + id + "/decision").with(as("admin-1", "ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"decision\":\"APPROVE\"}"), 200);
        assertEquals("PUBLISHED", decision.get("status").asText());

        JsonNode published = nextMessage(queue.getName());
        assertEquals("EventPublished", published.get("messageType").asText());
        assertEquals(id, published.get("catalogEventId").asText());
        assertEquals(1, published.get("ticketTypes").size());
        assertEquals(150, published.get("ticketTypes").get(0).get("capacity").asInt());

        // public search & read
        JsonNode found = call(get("/api/events").param("city", city.toLowerCase()).param("category", "MUSIC")
                .param("keyword", "gnawa").param("date", startsAt.substring(0, 10)), 200);
        assertEquals(1, found.size());
        assertEquals(id, found.get(0).get("id").asText());
        call(get("/api/events/" + id), 200);

        // cancel -> EventCancelled
        assertEquals("CANCELLED", call(post("/api/events/" + id + "/cancel").with(as("org-1", "ORGANIZER"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Artist ill\"}"), 200)
                .get("status").asText());
        JsonNode cancelled = nextMessage(queue.getName());
        assertEquals("EventCancelled", cancelled.get("messageType").asText());
        assertEquals("Artist ill", cancelled.get("reason").asText());
        call(post("/api/events/" + id + "/cancel").with(as("org-1", "ORGANIZER")), 409);
        assertEquals(0, call(get("/api/events").param("city", city), 200).size());

        // REMOVE of a never-published submitted event deletes it and sends nothing
        JsonNode second = call(post("/api/events").with(as("org-1", "ORGANIZER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"title":"Removed","venue":"V","city":"%s","category":"music","startsAt":"%s",
                         "ticketTypes":[{"name":"A","priceCents":0,"capacity":5}]}
                        """.formatted(city, startsAt)), 201);
        String secondId = second.get("id").asText();
        call(post("/api/events/" + secondId + "/submit").with(as("org-1", "ORGANIZER")), 200);
        JsonNode removed = call(post("/api/admin/events/" + secondId + "/decision").with(as("admin-1", "ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"decision\":\"REMOVE\"}"), 200);
        assertEquals("REMOVED", removed.get("outcome").asText());
        call(get("/api/events/" + secondId).with(as("admin-1", "ADMIN")), 404);
        assertEquals(0, jdbc.sql("SELECT count(*) FROM ticket_types WHERE event_id = CAST(:id AS uuid)")
                .param("id", secondId).query(Integer.class).single());

        // everything published has been relayed
        assertEquals(0, jdbc.sql("SELECT count(*) FROM outbox_messages WHERE published_at IS NULL")
                .query(Integer.class).single());
        assertTrue(rabbitTemplate.receive(queue.getName(), 300) == null, "no extra messages");
    }

    private JsonNode nextMessage(String queue) throws Exception {
        Message message = rabbitTemplate.receive(queue, 10_000);
        assertNotNull(message, "expected a message on " + queue);
        assertEquals("application/json", message.getMessageProperties().getContentType());
        return json.readTree(new String(message.getBody(), StandardCharsets.UTF_8));
    }
}