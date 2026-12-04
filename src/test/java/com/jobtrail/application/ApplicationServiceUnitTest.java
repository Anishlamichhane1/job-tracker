package com.jobtrail.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ApplicationServiceUnitTest {

    @Test
    void guessesSourceFromUrl() {
        assertThat(ApplicationService.guessSource("https://www.linkedin.com/jobs/view/1")).isEqualTo(Source.LINKEDIN);
        assertThat(ApplicationService.guessSource("https://jobs.lever.co/acme/1")).isEqualTo(Source.LEVER);
        assertThat(ApplicationService.guessSource("https://acme.wd5.myworkdayjobs.com/x")).isEqualTo(Source.WORKDAY);
        assertThat(ApplicationService.guessSource("https://acme.com/careers")).isEqualTo(Source.OTHER);
        assertThat(ApplicationService.guessSource(null)).isEqualTo(Source.OTHER);
    }

    @Test
    void csvQuotesAndBlocksFormulas() {
        assertThat(ApplicationService.csv("Acme, Inc. \"AI\"")).isEqualTo("\"Acme, Inc. \"\"AI\"\"\"");
        assertThat(ApplicationService.csv("=HYPERLINK(\"x\")")).startsWith("\"'=");
        assertThat(ApplicationService.csv(null)).isEmpty();
    }
}
