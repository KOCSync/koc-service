package com.influencer.koc.infra.social;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.influencer.koc.core.application.port.out.YouTubePublishingPort;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Autowired;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;

@Component
public class YouTubePublishingClient implements YouTubePublishingPort {
    private static final String UPLOAD_URL = "https://www.googleapis.com/upload/youtube/v3/videos?uploadType=resumable&part=snippet,status,paidProductPlacementDetails";
    private final HttpClient http;
    private final ObjectMapper json;
    private final YouTubeQuotaBudget budget;

    @Autowired
    public YouTubePublishingClient(YouTubeQuotaBudget budget, ObjectMapper json) {
        this(budget, json, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER).build());
    }
    YouTubePublishingClient(YouTubeQuotaBudget budget, ObjectMapper json, HttpClient http) {
        this.budget = budget; this.json = json; this.http = http;
    }
    @Override public void requireEnabled() {
        if (!budget.enabled()) throw new Failure("PUBLISHING_DISABLED");
    }

    @Override
    public String initiate(UUID koc, String token, Settings s, long size) {
        byte[] metadata;
        try {
            metadata = json.writeValueAsBytes(Map.of("snippet", Map.of("title", s.title(), "description", s.description()),
                    "status", Map.of("privacyStatus", s.privacy(), "selfDeclaredMadeForKids", s.madeForKids()),
                    "paidProductPlacementDetails", Map.of("hasPaidProductPlacement", s.paidPromotion())));
        } catch (Exception e) { throw new Failure("INVALID_METADATA"); }
        budget.takeUpload(koc);
        var request = request(UPLOAD_URL, token).header("Content-Type", "application/json; charset=UTF-8")
                .header("X-Upload-Content-Type", "video/mp4").header("X-Upload-Content-Length", Long.toString(size))
                .POST(HttpRequest.BodyPublishers.ofByteArray(metadata)).build();
        var r = send(request, "UPLOAD");
        if (r.statusCode() != 200) throw new Failure("UPSTREAM_TEMPORARY");
        String session = r.headers().firstValue("Location").orElseThrow(() -> new Failure("INVALID_UPLOAD_SESSION"));
        validateSession(session);
        return session;
    }

    @Override public Progress probe(String token, String session, long size) {
        validateSession(session);
        return progress(send(request(session, token).header("Content-Range", "bytes */" + size)
                .PUT(HttpRequest.BodyPublishers.noBody()).build(), "UPLOAD"), size);
    }

    @Override public Progress upload(String token, String session, long size, long offset, byte[] bytes) {
        validateSession(session);
        if (size <= 0 || offset < 0 || offset >= size || bytes == null || bytes.length == 0
                || bytes.length > 8 * 1024 * 1024 || offset + bytes.length > size
                || (offset + bytes.length < size && bytes.length % (256 * 1024) != 0)) throw new Failure("INVALID_CHUNK");
        return progress(send(request(session, token).header("Content-Type", "video/mp4")
                .header("Content-Range", "bytes " + offset + "-" + (offset + bytes.length - 1) + "/" + size)
                .PUT(HttpRequest.BodyPublishers.ofByteArray(bytes)).build(), "UPLOAD"), size);
    }

    @Override public Video status(String token, String video, String channel) {
        validateVideo(video); budget.take("DATA");
        var r = send(request("https://www.googleapis.com/youtube/v3/videos?part=snippet,status,processingDetails&id=" + video, token).GET().build(), "DATA");
        var items = body(r).path("items");
        if (!items.isArray() || items.size() != 1) throw new Failure("VIDEO_NOT_FOUND");
        var v = items.get(0);
        if (!channel.equals(v.path("snippet").path("channelId").asText())) throw new Failure("CHANNEL_MISMATCH");
        String processing = v.path("processingDetails").path("processingStatus").asText("");
        String upload = v.path("status").path("uploadStatus").asText("");
        if ("failed".equals(processing) || "terminated".equals(processing)
                || Set.of("failed", "rejected", "deleted").contains(upload)) throw new Failure("PROCESSING_FAILED");
        return new Video(video, "succeeded".equals(processing) && "processed".equals(upload) ? "READY" : "PROCESSING",
                v.path("status").path("privacyStatus").asText());
    }

    @Override public List<AnalyticsDay> analytics(String token, String video, String start, String end) {
        validateVideo(video); budget.take("ANALYTICS");
        var r = send(request("https://youtubeanalytics.googleapis.com/v2/reports?ids=channel%3D%3DMINE"
                + "&dimensions=day&metrics=views,estimatedMinutesWatched,averageViewDuration,shares&filters=video%3D%3D" + video
                + "&startDate=" + start + "&endDate=" + end + "&sort=day", token).GET().build(), "ANALYTICS");
        var result = body(r); var headers = result.path("columnHeaders");
        var expected = List.of("day", "views", "estimatedMinutesWatched", "averageViewDuration", "shares");
        if (!headers.isArray() || headers.size() != expected.size()) throw new Failure("INVALID_ANALYTICS_RESPONSE");
        for (int i = 0; i < expected.size(); i++) if (!expected.get(i).equals(headers.get(i).path("name").asText())) throw new Failure("INVALID_ANALYTICS_RESPONSE");
        var rows = result.path("rows");
        if (rows.isMissingNode() || rows.isNull()) return List.of(); // Data can be delayed; never fabricate zero rows.
        if (!rows.isArray()) throw new Failure("INVALID_ANALYTICS_RESPONSE");
        var days = new ArrayList<AnalyticsDay>();
        for (var row : rows) {
            if (!row.isArray() || row.size() != 5 || !row.get(0).isTextual()) throw new Failure("INVALID_ANALYTICS_RESPONSE");
            for (int i = 1; i < 5; i++) if (!row.get(i).isNumber() || row.get(i).asDouble() < 0) throw new Failure("INVALID_ANALYTICS_RESPONSE");
            days.add(new AnalyticsDay(row.get(0).asText(), row.get(1).longValue(), row.get(2).doubleValue(), row.get(3).doubleValue(), row.get(4).longValue()));
        }
        return List.copyOf(days);
    }

    static void validateSession(String value) {
        try {
            var u = URI.create(value);
            if (!"https".equals(u.getScheme()) || !Set.of("www.googleapis.com", "youtube.googleapis.com").contains(u.getHost())
                    || u.getUserInfo() != null || u.getFragment() != null || (u.getPort() != -1 && u.getPort() != 443)
                    || !"/upload/youtube/v3/videos".equals(u.getRawPath()) || u.getRawQuery() == null
                    || !u.getRawQuery().matches(".*(?:^|&)upload_id=[A-Za-z0-9_.~-]+(?:&.*)?")) throw new IllegalArgumentException();
        } catch (Exception e) { throw new Failure("INVALID_UPLOAD_SESSION"); }
    }
    private static void validateVideo(String id) { if (id == null || !id.matches("[A-Za-z0-9_-]{11}")) throw new Failure("INVALID_VIDEO_ID"); }
    private HttpRequest.Builder request(String uri, String token) {
        return HttpRequest.newBuilder(URI.create(uri)).timeout(Duration.ofSeconds(30)).header("Authorization", "Bearer " + token);
    }
    private HttpResponse<String> send(HttpRequest request, String bucket) {
        HttpResponse<String> r;
        try { r = http.send(request, HttpResponse.BodyHandlers.ofString()); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new Failure("UPSTREAM_TEMPORARY"); }
        catch (java.io.IOException e) { throw new Failure("UPSTREAM_TEMPORARY"); }
        int status = r.statusCode();
        if (status == 200 || status == 201 || status == 308) return r;
        if (status >= 500) throw new Failure("UPSTREAM_TEMPORARY");
        if (status == 429) throw new Failure("RATE_LIMIT");
        if (status == 404 || status == 410) throw new Failure("SESSION_EXPIRED");
        String reason = body(r).path("error").path("errors").path(0).path("reason").asText();
        if ("uploadLimitExceeded".equals(reason)) throw new Failure("QUOTA_ACCOUNT", budget.resetAt());
        if (Set.of("quotaExceeded", "dailyLimitExceeded").contains(reason)) {
            budget.block(bucket); throw new Failure("QUOTA_" + bucket, budget.resetAt());
        }
        if (status == 429 || Set.of("rateLimitExceeded", "userRateLimitExceeded").contains(reason)) throw new Failure("RATE_LIMIT");
        if (status == 401) throw new Failure("REAUTH_REQUIRED");
        if (status == 403) throw new Failure("PERMISSION_REQUIRED");
        if (status == 404 || status == 410) throw new Failure("SESSION_EXPIRED");
        throw new Failure(status >= 500 ? "UPSTREAM_TEMPORARY" : "UPLOAD_REJECTED");
    }
    private JsonNode body(HttpResponse<String> r) {
        try { return r.body() == null || r.body().isBlank() ? json.createObjectNode() : json.readTree(r.body()); }
        catch (Exception e) { throw new Failure("INVALID_PROVIDER_RESPONSE"); }
    }
    private Progress progress(HttpResponse<String> r, long size) {
        if (r.statusCode() == 308) {
            String range = r.headers().firstValue("Range").orElse("");
            if (range.isEmpty()) return new Progress(0, null);
            if (!range.matches("bytes=0-[0-9]+")) throw new Failure("INVALID_PROVIDER_RESPONSE");
            long next;
            try { next = Math.addExact(Long.parseLong(range.substring(8)), 1); }
            catch (RuntimeException e) { throw new Failure("INVALID_PROVIDER_RESPONSE"); }
            if (next < 0 || next > size) throw new Failure("INVALID_PROVIDER_RESPONSE");
            return new Progress(next, null);
        }
        String id = body(r).path("id").asText(); validateVideo(id);
        return new Progress(size, id);
    }
}
