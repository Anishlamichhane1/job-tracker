package com.jobtrail.stats;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import com.jobtrail.IntegrationTest;

class StatsControllerTest extends IntegrationTest {

    @Test
    void statsReflectOnlyTheCallersApplications() throws Exception {
        String auth = newUser();
        long a = createApp(auth, "{\"company\":\"A\",\"title\":\"x\",\"status\":\"APPLIED\",\"source\":\"REFERRAL\"}");
        createApp(auth, "{\"company\":\"B\",\"title\":\"x\",\"status\":\"APPLIED\",\"source\":\"LINKEDIN\"}");
        createApp(auth, "{\"company\":\"C\",\"title\":\"x\"}");
        mvc.perform(patch("/api/applications/" + a + "/status").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"INTERVIEWING\"}"));

        createApp(newUser(), "{\"company\":\"Other user\",\"title\":\"x\",\"status\":\"APPLIED\"}");

        mvc.perform(get("/api/stats").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.applied").value(2))
                .andExpect(jsonPath("$.responseRate").value(0.5))
                .andExpect(jsonPath("$.interviewRate").value(0.5))
                .andExpect(jsonPath("$.averageDaysToFirstResponse").value(0.0))
                .andExpect(jsonPath("$.byStatus.SAVED").value(1))
                .andExpect(jsonPath("$.perWeek.length()").value(8));
    }
}
