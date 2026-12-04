package com.jobtrail.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class UrlNormalizerTest {

    @Test
    void blankBecomesNull() {
        assertThat(UrlNormalizer.normalize(null)).isNull();
        assertThat(UrlNormalizer.normalize("   ")).isNull();
    }

    @Test
    void removesTrackingParamsFragmentAndTrailingSlash() {
        assertThat(UrlNormalizer.normalize(
                "https://WWW.LinkedIn.com/jobs/view/12345/?refId=abc&trackingId=xyz&utm_source=email#top"))
                .isEqualTo("https://www.linkedin.com/jobs/view/12345");
    }

    @Test
    void keepsParamsThatIdentifyTheJob() {
        assertThat(UrlNormalizer.normalize("https://www.indeed.com/viewjob?jk=abc123&from=serp"))
                .isEqualTo("https://www.indeed.com/viewjob?jk=abc123");
        assertThat(UrlNormalizer.normalize("https://boards.greenhouse.io/acme/jobs/1?gh_jid=1&gh_src=x"))
                .isEqualTo("https://boards.greenhouse.io/acme/jobs/1?gh_jid=1");
    }

    @Test
    void leavesNonUrlTextAlone() {
        assertThat(UrlNormalizer.normalize(" not a url ")).isEqualTo("not a url");
    }
}
