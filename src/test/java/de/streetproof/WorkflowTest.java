package de.streetproof;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.filter.OncePerRequestFilter;

class WorkflowTest {
    private static ConfigurableApplicationContext application;
    private static MockMvc mvc;
    private static ObjectMapper json;

    @BeforeAll
    static void start() {
        application = new SpringApplicationBuilder(StreetProof.class).run(
                "--server.port=0", "--streetproof.store=memory", "--streetproof.surface=local",
                "--STREETPROOF_SECURE_COOKIE=false");
        json = application.getBean(ObjectMapper.class);
        mvc = MockMvcBuilders.webAppContextSetup((WebApplicationContext) application)
                .addFilters(application.getBean("accessFilter", OncePerRequestFilter.class)).build();
    }

    @AfterAll
    static void stop() { if (application != null) application.close(); }

    private Cookie session;

    @BeforeEach
    void freshSession() throws Exception {
        String setCookie = mvc.perform(get("/api/session")).andExpect(status().isOk())
                .andReturn().getResponse().getHeader("Set-Cookie");
        session = new Cookie("sp-demo", setCookie.split("[=;]", 3)[1]);
    }

    @Test
    void evidenceChangesDecisionAndRejectsStaleApproval() throws Exception {
        String report = report("Hole outside 18, on the bakery side", "one");
        String path = "/api/reports/" + report;
        String oldDecision = call(post(path + "/investigations"), "a", "{\"version\":1}", 200)
                .path("id").asText();

        call(put("/api/demo/fixture"), "fixture", "{\"surface\":\"temporary\"}", 200);
        call(post(path + "/approvals"), "old", approval(oldDecision, 1), 409);
        var draft = call(post(path + "/investigations"), "b", "{\"version\":1}", 200);
        assertThat(draft.path("action").asText()).isEqualTo("check_active_job");
        assertThat(draft.path("providerStatus").asText()).isEqualTo("stub");
        String decision = draft.path("id").asText();
        var receipt = call(post(path + "/approvals"), "approve", approval(decision, 2), 200);
        assertThat(call(post(path + "/approvals"), "approve-retry", approval(decision, 2), 200))
                .isEqualTo(receipt);
        mvc.perform(get("/api/queue").cookie(session)).andExpect(jsonPath("$.items.length()").value(1));
        mvc.perform(get(path)).andExpect(status().isNotFound());
        assertThat(call(post(path + "/investigations"), "b", "{\"version\":1}", 200).path("id").asText())
                .isEqualTo(decision);
        call(post(path + "/investigations"), "b", "{\"version\":2}", 409);
    }

    @Test
    void uncertainFrontageCannotBeApproved() throws Exception {
        String path = "/api/reports/" + report("The pavements in front of number 18 are damaged", "ambiguous");
        var draft = call(post(path + "/investigations"), "investigate", "{\"version\":1}", 200);
        assertThat(draft.path("action").asText()).isEqualTo("clarify_location");
        assertThat(draft.path("missingEvidence").size()).isEqualTo(1);
        call(post(path + "/approvals"), "no", approval(draft.path("id").asText(), 1), 409);
    }

    @Test
    void petitionPublishesOnlyReviewedEstimateAndSupportIsIdempotent() throws Exception {
        String caseId = report("Hole by the bakery. Contact person@example.org", "report");
        var petition = call(post("/api/petitions"), "petition",
                "{\"title\":\"Broken pavement\",\"description\":\"Call person@example.org\",\"location\":\"Beispielstraße 18\"}", 201);
        String id = petition.path("id").asText();
        mvc.perform(get("/api/petitions/" + id).cookie(session)).andExpect(status().isNotFound());
        call(post("/api/moderation/petitions/" + id + "/decision"), "publish",
                json.writeValueAsString(Api.data("version", 1, "action", "publish", "reason", "Verified",
                    "caseId", caseId, "publicTitle", "Broken pavement", "publicDescription", "Surface defect",
                    "publicLocation", "Beispielstraße")), 200);
        for (int i = 0; i < 2; i++) mvc.perform(put("/api/petitions/" + id + "/support").cookie(session))
                .andExpect(jsonPath("$.supportCount").value(1));
        for (int i = 0; i < 2; i++) mvc.perform(delete("/api/petitions/" + id + "/support").cookie(session))
                .andExpect(jsonPath("$.supportCount").value(0));

        String path = "/api/reports/" + caseId + "/estimates";
        var estimate = call(post(path), "estimate", """
                {"rateCardId":"demo-pavement","rateCardVersion":1,"expectedScopeVersion":0,"scope":"Pavement patch",
                 "repairType":"pavement","quantity":8,"unit":"m²","confirmed":true,"measurementSource":"Tape"}
                """, 200);
        assertThat(estimate.path("low").path("total").decimalValue()).isEqualByComparingTo(new BigDecimal("605"));
        assertThat(estimate.path("high").path("total").decimalValue()).isEqualByComparingTo(new BigDecimal("825"));
        mvc.perform(get("/api/petitions/" + id).cookie(session)).andExpect(jsonPath("$.estimate").doesNotExist());
        call(post(path + "/" + estimate.path("id").asText() + "/approval"), "approve-estimate",
                "{\"version\":1,\"scopeVersion\":1,\"rateCardVersion\":1,\"publish\":true}", 200);
        mvc.perform(get("/api/petitions/" + id).cookie(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.estimate.status").value("approved"))
                .andExpect(jsonPath("$.estimate.high.total").value(825))
                .andExpect(jsonPath("$.caseId").doesNotExist())
                .andExpect(jsonPath("$.estimate.measurementSource").doesNotExist());
    }

    @Test
    void photoTicketIsSharedAndReachesInspectorWorkflow() throws Exception {
        byte[] image = java.util.Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRaoAAAAASUVORK5CYII=");
        var photo = new MockMultipartFile("photo", "street.png", "image/png", image);
        var submit = multipart("/api/tickets").file(photo).param("street", "Beispielstraße")
                .param("text", "Hole outside 18, on the bakery side").cookie(session)
                .header("Idempotency-Key", "photo-ticket");
        var result = json.readTree(mvc.perform(submit).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsByteArray());
        String ticketId = result.path("id").asText();
        assertThat(ticketId).isNotBlank();
        mvc.perform(submit).andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(ticketId));
        mvc.perform(multipart("/api/tickets").param("street", "Beispielstraße").param("text", "Hole")
                .cookie(session).header("Idempotency-Key", "missing-photo")).andExpect(status().isUnprocessableEntity());
        var invalidPhoto = new MockMultipartFile("photo", "street.png", "image/png", new byte[]{1, 2, 3});
        mvc.perform(multipart("/api/tickets").file(invalidPhoto).param("street", "Beispielstraße").param("text", "Hole")
                .cookie(session).header("Idempotency-Key", "invalid-photo")).andExpect(status().isUnprocessableEntity());

        var visitor = mvc.perform(get("/api/tickets")).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(ticketId)).andExpect(jsonPath("$.items[0].text").doesNotExist())
                .andReturn().getResponse();
        var secondSession = new Cookie("sp-demo", visitor.getHeader("Set-Cookie").split("[=;]", 3)[1]);
        mvc.perform(get("/api/tickets/" + ticketId + "/photo").cookie(secondSession))
                .andExpect(status().isOk()).andExpect(content().contentType("image/jpeg"));
        for (int i = 0; i < 2; i++) mvc.perform(put("/api/tickets/" + ticketId + "/vote").cookie(secondSession))
                .andExpect(status().isOk()).andExpect(jsonPath("$.votes").value(1));
        mvc.perform(get("/api/tickets").cookie(session)).andExpect(jsonPath("$.items[0].votes").value(1))
                .andExpect(jsonPath("$.items[0].voted").value(false));

        var reports = json.readTree(mvc.perform(get("/api/reports").cookie(secondSession)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray());
        String reportId = reports.path("items").get(0).path("id").asText();
        String path = "/api/reports/" + reportId;
        mvc.perform(get(path + "/photo").cookie(secondSession)).andExpect(status().isOk())
                .andExpect(content().contentType("image/jpeg"));
        var decision = call(post(path + "/investigations"), "photo-investigation", "{\"version\":1}", 200);
        var receipt = call(post(path + "/approvals"), "photo-approval", approval(decision.path("id").asText(), 1), 200);
        mvc.perform(get("/api/queue").cookie(session)).andExpect(jsonPath("$.items[0].id").value(receipt.path("id").asText()));
        call(post(path + "/outcomes"), "photo-outcome",
                "{\"version\":2,\"status\":\"repaired\",\"finding\":\"Surface repaired\",\"evidenceReference\":\"site visit\"}", 200);
        mvc.perform(get("/api/tickets").cookie(secondSession)).andExpect(jsonPath("$.items[0].status").value("repaired"));
        mvc.perform(delete("/api/tickets/" + ticketId + "/vote").cookie(secondSession))
                .andExpect(status().isOk()).andExpect(jsonPath("$.votes").value(0));
    }

    @Test
    void rejectsCrossOriginWrites() throws Exception {
        mvc.perform(post("/api/reports").cookie(session).header("Origin", "https://foreign.example")
                .contentType("application/json").content("{}")).andExpect(status().isForbidden());
    }

    private String report(String description, String key) throws Exception {
        return call(post("/api/reports"), key, json.writeValueAsString(
                Api.data("text", description, "street", "Beispielstraße")), 201).path("id").asText();
    }

    private String approval(String decision, int version) throws Exception {
        return json.writeValueAsString(Api.data("decisionId", decision, "expectedSourceVersions", Api.data("F-42", version)));
    }

    private JsonNode call(MockHttpServletRequestBuilder request, String key, String body, int expected) throws Exception {
        byte[] response = mvc.perform(request.cookie(session).header("Idempotency-Key", key)
                .contentType("application/json").content(body)).andExpect(status().is(expected))
                .andReturn().getResponse().getContentAsByteArray();
        return json.readTree(response);
    }
}
