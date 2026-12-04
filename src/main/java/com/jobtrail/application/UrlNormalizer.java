package com.jobtrail.application;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Cleans up posting URLs so the duplicate check works:
 * the same LinkedIn job opened from search and from an email has different tracking
 * parameters, but it's the same job.
 */
public final class UrlNormalizer {

    private static final Set<String> TRACKING_PARAMS = Set.of(
            "trk", "trkinfo", "refid", "trackingid", "lipi", "ebp",
            "gh_src", "gh_jid_src", "lever-origin", "lever-source", "lever-source[]",
            "ref", "src", "source", "from", "fbclid", "gclid", "mc_cid", "mc_eid");

    private UrlNormalizer() {
    }

    /** Returns null for blank input, so "no URL" is stored as NULL. */
    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        try {
            URI uri = new URI(trimmed);
            if (uri.getScheme() == null || uri.getHost() == null) {
                return trimmed;
            }
            String query = uri.getRawQuery() == null ? null : Arrays.stream(uri.getRawQuery().split("&"))
                    .filter(p -> !p.isBlank())
                    .filter(p -> !isTracking(p.split("=", 2)[0]))
                    .collect(Collectors.joining("&"));
            String path = uri.getRawPath() == null ? "" : uri.getRawPath();
            if (path.length() > 1 && path.endsWith("/")) {
                path = path.substring(0, path.length() - 1);
            }
            StringBuilder sb = new StringBuilder()
                    .append(uri.getScheme().toLowerCase(Locale.ROOT)).append("://")
                    .append(uri.getHost().toLowerCase(Locale.ROOT));
            if (uri.getPort() != -1) {
                sb.append(':').append(uri.getPort());
            }
            sb.append(path);
            if (query != null && !query.isEmpty()) {
                sb.append('?').append(query);
            }
            // The #fragment is dropped on purpose: it never identifies a different job.
            return sb.toString();
        } catch (URISyntaxException e) {
            return trimmed;
        }
    }

    private static boolean isTracking(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.startsWith("utm_") || TRACKING_PARAMS.contains(lower);
    }
}
