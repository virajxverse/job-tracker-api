package com.jobtracker.jobapplication;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.jobtracker.ApiTestSupport;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class JobApplicationApiTest extends ApiTestSupport {

    private static final String BASE = "/api/applications";

    private String token;

    @BeforeEach
    void logIn() throws Exception {
        token = bearerTokenForNewUser();
    }

    @Test
    void createdApplicationCanBeReadBack() throws Exception {
        long id = create(token, "Acme", "APPLIED", "2026-01-15");

        send(token, get(BASE + "/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.company").value("Acme"))
                .andExpect(jsonPath("$.role").value("Backend Engineer"))
                .andExpect(jsonPath("$.status").value("APPLIED"))
                .andExpect(jsonPath("$.appliedOn").value("2026-01-15"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());
    }

    @Test
    void createPointsToTheNewResource() throws Exception {
        send(token, json(post(BASE), body("Acme", "APPLIED", "2026-01-15")))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", org.hamcrest.Matchers.containsString(BASE + "/")));
    }

    @Test
    void listShowsOnlyTheCallersApplicationsNewestFirst() throws Exception {
        create(token, "Older", "APPLIED", "2026-01-01");
        create(token, "Newer", "APPLIED", "2026-02-01");
        create(bearerTokenForNewUser(), "SomeoneElses", "APPLIED", "2026-03-01");

        send(token, get(BASE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].company", contains("Newer", "Older")))
                .andExpect(jsonPath("$.totalItems").value(2));
    }

    @Test
    void listCanFilterByStatus() throws Exception {
        create(token, "Waiting", "APPLIED", "2026-01-01");
        create(token, "Won", "OFFER", "2026-01-02");

        send(token, get(BASE).param("status", "OFFER"))
                .andExpect(jsonPath("$.items[*].company", contains("Won")));
    }

    @Test
    void listIsPaged() throws Exception {
        create(token, "First", "APPLIED", "2026-01-01");
        create(token, "Second", "APPLIED", "2026-01-02");

        send(token, get(BASE).param("page", "1").param("size", "1"))
                .andExpect(jsonPath("$.items[*].company", contains("First")))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @ParameterizedTest
    @ValueSource(strings = {"page=-1", "page=2000000000", "size=0", "size=101", "status=HIRED", "page=abc"})
    void listRejectsBadQueryParameters(String parameter) throws Exception {
        String[] nameAndValue = parameter.split("=");

        send(token, get(BASE).param(nameAndValue[0], nameAndValue[1])).andExpect(status().isBadRequest());
    }

    @Test
    void updateReplacesTheApplication() throws Exception {
        long id = create(token, "Acme", "APPLIED", "2026-01-15");

        send(token, json(put(BASE + "/" + id), body("Acme", "INTERVIEWING", "2026-01-15")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INTERVIEWING"));
        send(token, get(BASE + "/" + id)).andExpect(jsonPath("$.status").value("INTERVIEWING"));
    }

    @Test
    void deletedApplicationIsGone() throws Exception {
        long id = create(token, "Acme", "APPLIED", "2026-01-15");

        send(token, delete(BASE + "/" + id)).andExpect(status().isNoContent());

        send(token, get(BASE + "/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void anotherUsersApplicationLooksLikeItDoesNotExist() throws Exception {
        long id = create(token, "Acme", "APPLIED", "2026-01-15");
        String stranger = bearerTokenForNewUser();

        send(stranger, get(BASE + "/" + id)).andExpect(status().isNotFound());
        send(stranger, json(put(BASE + "/" + id), body("Hijacked", "REJECTED", "2026-01-15")))
                .andExpect(status().isNotFound());
        send(stranger, delete(BASE + "/" + id)).andExpect(status().isNotFound());

        send(token, get(BASE + "/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.company").value("Acme"));
    }

    @Test
    void createReportsEveryInvalidField() throws Exception {
        String tomorrow = LocalDate.now().plusDays(1).toString();
        String invalid = """
                {"company": " ", "role": "", "appliedOn": "%s", "jobUrl": "javascript:alert(1)", "notes": "%s"}"""
                .formatted(tomorrow, "x".repeat(2001));

        send(token, json(post(BASE), invalid))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.company").exists())
                .andExpect(jsonPath("$.errors.role").exists())
                .andExpect(jsonPath("$.errors.status").exists())
                .andExpect(jsonPath("$.errors.appliedOn").exists())
                .andExpect(jsonPath("$.errors.jobUrl").exists())
                .andExpect(jsonPath("$.errors.notes").exists());
    }

    @Test
    void createRejectsUnknownStatus() throws Exception {
        send(token, json(post(BASE), body("Acme", "HIRED", "2026-01-15"))).andExpect(status().isBadRequest());
    }

    @Test
    void errorsNameTheMissingApplication() throws Exception {
        send(token, get(BASE + "/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail", endsWith("999999 was not found")));
    }

    private long create(String owner, String company, String status, String appliedOn) throws Exception {
        String response = send(owner, json(post(BASE), body(company, status, appliedOn)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.<Integer>read(response, "$.id");
    }

    private ResultActions send(String owner, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Authorization", owner));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static String body(String company, String status, String appliedOn) {
        return """
                {"company": "%s", "role": "Backend Engineer", "status": "%s", "appliedOn": "%s"}"""
                .formatted(company, status, appliedOn);
    }
}
