package com.jobtrail.application;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import com.jobtrail.IntegrationTest;

class ApplicationControllerTest extends IntegrationTest {

    // Same zone as application.yml's default, so "today" matches the server's idea of today.
    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("America/Chicago"));

    private static final String ACME = """
            {"company":"Acme","title":"Backend Engineer","location":"Remote",
             "url":"https://boards.greenhouse.io/acme/jobs/111","salary":"$90k"}""";

    @Test
    void createReturns201WithDefaults() throws Exception {
        String auth = newUser();
        mvc.perform(post("/api/applications").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content(ACME))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.status").value("SAVED"))
                .andExpect(jsonPath("$.source").value("GREENHOUSE")) // guessed from the URL
                .andExpect(jsonPath("$.followUpOn").isEmpty());
    }

    @Test
    void missingRequiredFieldsIs400() throws Exception {
        String auth = newUser();
        mvc.perform(post("/api/applications").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"company\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.company").exists())
                .andExpect(jsonPath("$.errors.title").exists());
    }

    @Test
    void invalidStatusValueIs400() throws Exception {
        String auth = newUser();
        mvc.perform(post("/api/applications").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"company\":\"A\",\"title\":\"B\",\"status\":\"HIRED\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void duplicateUrlIs409WithExistingId() throws Exception {
        String auth = newUser();
        long id = createApp(auth, ACME);
        // Same job, different tracking junk -> still a duplicate.
        mvc.perform(post("/api/applications").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"company\":\"Acme\",\"title\":\"x\","
                                + "\"url\":\"https://boards.greenhouse.io/acme/jobs/111/?gh_src=linkedin#apply\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.existingId").value(id));
    }

    @Test
    void sameUrlIsFineForDifferentUsers() throws Exception {
        createApp(newUser(), ACME);
        createApp(newUser(), ACME);
    }

    @Test
    void getUpdateAndDelete() throws Exception {
        String auth = newUser();
        long id = createApp(auth, ACME);

        mvc.perform(get("/api/applications/" + id).header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.company").value("Acme"));

        // PATCH only changes the fields you send.
        mvc.perform(patch("/api/applications/" + id).header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notes\":\"Referred by Sam\",\"location\":\"\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notes").value("Referred by Sam"))
                .andExpect(jsonPath("$.location").isEmpty())
                .andExpect(jsonPath("$.company").value("Acme"))
                .andExpect(jsonPath("$.salary").value("$90k"));

        mvc.perform(delete("/api/applications/" + id).header("Authorization", auth))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/applications/" + id).header("Authorization", auth))
                .andExpect(status().isNotFound());
    }

    @Test
    void updateToAnotherSavedUrlIs409() throws Exception {
        String auth = newUser();
        long first = createApp(auth, ACME);
        long second = createApp(auth, "{\"company\":\"Beta\",\"title\":\"Dev\",\"url\":\"https://jobs.lever.co/beta/1\"}");
        mvc.perform(patch("/api/applications/" + second).header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://boards.greenhouse.io/acme/jobs/111\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.existingId").value(first));
    }

    @Test
    void listFiltersSearchesAndPages() throws Exception {
        String auth = newUser();
        createApp(auth, "{\"company\":\"Alpha Corp\",\"title\":\"Data Engineer\"}");
        createApp(auth, "{\"company\":\"Beta LLC\",\"title\":\"Java Developer\",\"status\":\"APPLIED\"}");
        createApp(auth, "{\"company\":\"Gamma\",\"title\":\"Data Analyst\",\"status\":\"APPLIED\"}");

        mvc.perform(get("/api/applications").header("Authorization", auth))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].company").value("Gamma")); // newest first

        mvc.perform(get("/api/applications?status=APPLIED").header("Authorization", auth))
                .andExpect(jsonPath("$.content", hasSize(2)));

        mvc.perform(get("/api/applications?q=DATA").header("Authorization", auth))
                .andExpect(jsonPath("$.content", hasSize(2)));

        mvc.perform(get("/api/applications?status=APPLIED&q=java").header("Authorization", auth))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].company").value("Beta LLC"));

        mvc.perform(get("/api/applications?size=2&page=1&sort=company,asc").header("Authorization", auth))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].company").value("Gamma"))
                .andExpect(jsonPath("$.totalPages").value(2));

        mvc.perform(get("/api/applications?sort=password").header("Authorization", auth))
                .andExpect(status().isBadRequest());
    }

    @Test
    void usersCannotSeeOrTouchEachOthersApplications() throws Exception {
        String alice = newUser();
        String bob = newUser();
        long aliceApp = createApp(alice, ACME);
        String path = "/api/applications/" + aliceApp;

        // Bob gets 404, not 403: he can't even learn that the id exists.
        mvc.perform(get(path).header("Authorization", bob)).andExpect(status().isNotFound());
        mvc.perform(patch(path).header("Authorization", bob).contentType(MediaType.APPLICATION_JSON)
                .content("{\"notes\":\"hacked\"}")).andExpect(status().isNotFound());
        mvc.perform(patch(path + "/status").header("Authorization", bob).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"REJECTED\"}")).andExpect(status().isNotFound());
        mvc.perform(get(path + "/history").header("Authorization", bob)).andExpect(status().isNotFound());
        mvc.perform(delete(path).header("Authorization", bob)).andExpect(status().isNotFound());
        mvc.perform(get("/api/applications").header("Authorization", bob))
                .andExpect(jsonPath("$.totalElements").value(0));

        // And Alice's row is untouched.
        mvc.perform(get(path).header("Authorization", alice))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notes").isEmpty())
                .andExpect(jsonPath("$.status").value("SAVED"));
    }

    @Test
    void statusChangeWritesHistoryAndSetsFollowUp() throws Exception {
        String auth = newUser();
        long id = createApp(auth, ACME);

        mvc.perform(patch("/api/applications/" + id + "/status").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"APPLIED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPLIED"))
                .andExpect(jsonPath("$.appliedOn").value(TODAY.toString()))
                .andExpect(jsonPath("$.followUpOn").value(TODAY.plusDays(7).toString()));

        mvc.perform(patch("/api/applications/" + id + "/status").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"INTERVIEWING\"}"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/applications/" + id + "/history").header("Authorization", auth))
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].fromStatus").isEmpty())
                .andExpect(jsonPath("$[0].toStatus").value("SAVED"))
                .andExpect(jsonPath("$[1].fromStatus").value("SAVED"))
                .andExpect(jsonPath("$[1].toStatus").value("APPLIED"))
                .andExpect(jsonPath("$[2].toStatus").value("INTERVIEWING"));
    }

    @Test
    void sameStatusTwiceDoesNotAddHistory() throws Exception {
        String auth = newUser();
        long id = createApp(auth, ACME);
        mvc.perform(patch("/api/applications/" + id + "/status").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SAVED\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/applications/" + id + "/history").header("Authorization", auth))
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void userChosenFollowUpIsKept() throws Exception {
        String auth = newUser();
        String custom = TODAY.plusDays(3).toString();
        mvc.perform(post("/api/applications").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"company\":\"A\",\"title\":\"B\",\"status\":\"APPLIED\",\"followUpOn\":\"" + custom + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.followUpOn").value(custom));
    }

    @Test
    void followUpsListsOnlyDueAndWaitingApplications() throws Exception {
        String auth = newUser();
        String tenDaysAgo = TODAY.minusDays(10).toString();
        // Applied 10 days ago -> follow-up was due 3 days ago.
        long overdue = createApp(auth, "{\"company\":\"Overdue\",\"title\":\"x\",\"status\":\"APPLIED\",\"appliedOn\":\"" + tenDaysAgo + "\"}");
        // Applied today -> due in 7 days, not yet.
        createApp(auth, "{\"company\":\"Fresh\",\"title\":\"x\",\"status\":\"APPLIED\"}");
        // Rejected jobs never need a follow-up, even with an old date.
        createApp(auth, "{\"company\":\"Nope\",\"title\":\"x\",\"status\":\"REJECTED\",\"followUpOn\":\"" + tenDaysAgo + "\"}");

        mvc.perform(get("/api/applications/follow-ups").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(overdue))
                .andExpect(jsonPath("$[0].followUpOn").value(TODAY.minusDays(3).toString()));
    }

    @Test
    void clearFollowUpRemovesTheDate() throws Exception {
        String auth = newUser();
        long id = createApp(auth, "{\"company\":\"A\",\"title\":\"B\",\"status\":\"APPLIED\"}");
        mvc.perform(patch("/api/applications/" + id).header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"clearFollowUpOn\":true}"))
                .andExpect(jsonPath("$.followUpOn").isEmpty());
    }

    @Test
    void exportsCsv() throws Exception {
        String auth = newUser();
        createApp(auth, ACME);
        mvc.perform(get("/api/applications/export.csv").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(content().string(containsString("\"Acme\",\"Backend Engineer\"")));
    }
}
