package com.checkflist.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import com.checkflist.model.ArtworkType;

/**
 * Searches for cover images across keyless public APIs and downloads the chosen
 * image into the managed covers directory ({@link LocalImageStorage#getCoversDir()})
 * using only standard JDK {@link HttpClient}.
 */
public class CoverSearchService {

    private static final String USER_AGENT = "LocalCheckflist/1.0 (desktop app)";
    private static final Duration TIMEOUT = Duration.ofSeconds(8);
    private static final int MAX_RESULTS = 18;
    private static final int MIN_PRIMARY_RESULTS = 6;
    private static final long MAX_IMAGE_BYTES = 20L * 1024L * 1024L;
    private static final int READ_BUFFER_SIZE = 8192;

    private static final HttpClient SHARED_CLIENT = HttpClient.newBuilder()
            .connectTimeout(TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private static final AtomicInteger WORKER_COUNTER = new AtomicInteger(1);
    private static final ExecutorService SEARCH_EXECUTOR = Executors.newFixedThreadPool(6, runnable -> {
        Thread thread = new Thread(runnable, "cover-source-" + WORKER_COUNTER.getAndIncrement());
        thread.setDaemon(true);
        return thread;
    });

    @FunctionalInterface
    private interface SourceQuery {
        List<WebCoverResult> execute() throws IOException, InterruptedException;
    }

    private record SourceOutcome(List<WebCoverResult> results, IOException ioError, InterruptedException interrupted) {
    }

    private record BatchOutcome(int totalSources, int failedSources, IOException lastError) {
    }

    private record FetchedImage(byte[] bytes, String contentType, String usedUrl) {
    }

    private record RawHttpResponse(int statusCode, String contentType, byte[] body) {
    }

    /** Creates the service backed by the shared {@link HttpClient}. */
    public CoverSearchService() {
    }

    /**
     * Searches the web for cover images according to the artwork type by
     * querying primary sources in parallel to minimize latency. Wikipedia is
     * only queried as a fallback when primary sources return fewer than
     * {@value #MIN_PRIMARY_RESULTS} results, capping the combined result at
     * {@value #MIN_PRIMARY_RESULTS}. If the query is a direct URL
     * ({@code http://} or {@code https://}), it is returned as a single result
     * so it can be downloaded directly.
     */
    public List<WebCoverResult> search(String query, ArtworkType type)
            throws IOException, InterruptedException {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        String trimmed = query.trim();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return List.of(new WebCoverResult("Imagen desde enlace", "URL directa", trimmed, trimmed, null));
        }

        ArtworkType effectiveType = type == null ? ArtworkType.FILM : type;
        Map<String, WebCoverResult> unique = new LinkedHashMap<>();

        BatchOutcome primary = executeSources(buildPrimarySources(trimmed, effectiveType), unique, MAX_RESULTS);
        int totalSources = primary.totalSources();
        int failedSources = primary.failedSources();
        IOException lastError = primary.lastError();

        if (unique.size() < MIN_PRIMARY_RESULTS) {
            List<SourceQuery> fallbackSources = buildFallbackSources(trimmed, effectiveType);
            if (!fallbackSources.isEmpty()) {
                BatchOutcome fallback = executeSources(fallbackSources, unique, MIN_PRIMARY_RESULTS);
                totalSources += fallback.totalSources();
                failedSources += fallback.failedSources();
                if (fallback.lastError() != null) {
                    lastError = fallback.lastError();
                }
            }
        }

        if (unique.isEmpty() && failedSources == totalSources && lastError != null) {
            throw lastError;
        }

        return new ArrayList<>(unique.values());
    }

    private BatchOutcome executeSources(
            List<SourceQuery> sources,
            Map<String, WebCoverResult> target,
            int maxTotal) throws InterruptedException {
        List<CompletableFuture<SourceOutcome>> futures = new ArrayList<>(sources.size());
        for (SourceQuery source : sources) {
            futures.add(CompletableFuture.supplyAsync(() -> {
                try {
                    return new SourceOutcome(source.execute(), null, null);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    return new SourceOutcome(List.of(), null, ex);
                } catch (IOException ex) {
                    return new SourceOutcome(List.of(), ex, null);
                } catch (RuntimeException ex) {
                    return new SourceOutcome(List.of(), new IOException("Unexpected response from source.", ex), null);
                }
            }, SEARCH_EXECUTOR));
        }

        int failedSources = 0;
        IOException lastError = null;
        try {
            for (CompletableFuture<SourceOutcome> future : futures) {
                SourceOutcome outcome = future.join();
                if (outcome.interrupted() != null) {
                    throw outcome.interrupted();
                }
                if (outcome.ioError() != null) {
                    failedSources++;
                    lastError = outcome.ioError();
                } else {
                    addAllUnique(target, outcome.results(), maxTotal);
                }
            }
        } catch (InterruptedException ex) {
            for (CompletableFuture<SourceOutcome> future : futures) {
                future.cancel(true);
            }
            throw ex;
        }
        return new BatchOutcome(sources.size(), failedSources, lastError);
    }

    /**
     * Downloads raw image bytes from {@code imageUrl} (or {@code fallbackUrl}
     * if the primary request fails), sending an application {@code User-Agent}
     * header to avoid HTTP 403 blocks on servers such as Wikimedia.
     */
    public byte[] fetchImageBytes(String imageUrl, String fallbackUrl)
            throws IOException, InterruptedException {
        return fetchImageWithFallback(imageUrl, fallbackUrl).bytes();
    }

    /**
     * Downloads the image from {@code imageUrl} (or {@code fallbackUrl} if the
     * primary request fails) and saves it under a unique name inside the
     * managed covers directory ({@link LocalImageStorage#getCoversDir()}).
     *
     * @return the local path of the saved file
     */
    public String downloadToCovers(String imageUrl, String fallbackUrl, String suggestedTitle)
            throws IOException, InterruptedException {
        return downloadToFolder(imageUrl, fallbackUrl, suggestedTitle, LocalImageStorage.getCoversDir());
    }

    /**
     * Downloads the image from {@code imageUrl} (or {@code fallbackUrl} if the
     * primary request fails) and saves it under a unique name inside
     * {@code targetFolder}.
     *
     * @return the local path of the saved file
     */
    public String downloadToFolder(
            String imageUrl,
            String fallbackUrl,
            String suggestedTitle,
            Path targetFolder) throws IOException, InterruptedException {
        FetchedImage image = fetchImageWithFallback(imageUrl, fallbackUrl);
        String extension = detectExtension(image.contentType(), image.usedUrl());
        return LocalImageStorage.saveOptimizedBytes(image.bytes(), suggestedTitle, extension, targetFolder);
    }

    private List<SourceQuery> buildPrimarySources(String query, ArtworkType type) {
        return switch (type) {
            case FILM -> List.of(
                    () -> searchImdb(query, ArtworkType.FILM, 12),
                    () -> searchItunes(query, "movie", "ES", 10),
                    () -> searchItunes(query, "movie", "US", 8));
            case SERIE -> List.of(
                    () -> searchImdb(query, ArtworkType.SERIE, 10),
                    () -> searchTvMaze(query, 12),
                    () -> searchItunes(query, "tvSeason", "ES", 8),
                    () -> searchItunes(query, "tvSeason", "US", 8));
            case VIDEOGAME -> List.of(
                    () -> searchSteam(query, 10),
                    () -> searchImdb(query, ArtworkType.VIDEOGAME, 8));
            case BOOK -> List.of(
                    () -> searchOpenLibrary(query, 10),
                    () -> searchGoogleBooks(query, 10),
                    () -> searchItunes(query, "ebook", "ES", 8),
                    () -> searchItunes(query, "ebook", "US", 6));
        };
    }

    private List<SourceQuery> buildFallbackSources(String query, ArtworkType type) {
        return switch (type) {
            case FILM -> List.of(
                    () -> searchWikipedia(query + " film", "en", 4));
            case SERIE -> List.of(
                    () -> searchWikipedia(query + " television series", "en", 4));
            case VIDEOGAME -> List.of(
                    () -> searchWikipedia(query + " video game", "en", 4),
                    () -> searchWikipedia(query + " videojuego", "es", 3));
            case BOOK -> List.of(
                    () -> searchWikipedia(query + " book", "en", 4));
        };
    }

    private FetchedImage fetchImageWithFallback(String imageUrl, String fallbackUrl)
            throws IOException, InterruptedException {
        IOException lastError = null;
        if (imageUrl != null && !imageUrl.isBlank()) {
            try {
                FetchedImage candidate = tryFetchImage(imageUrl);
                if (candidate != null) {
                    return candidate;
                }
            } catch (IOException ex) {
                lastError = ex;
            }
        }

        if (fallbackUrl != null && !fallbackUrl.isBlank() && !fallbackUrl.equals(imageUrl)) {
            FetchedImage candidate = tryFetchImage(fallbackUrl);
            if (candidate != null) {
                return candidate;
            }
        }

        if (lastError != null) {
            throw lastError;
        }
        throw new IOException("Could not download the selected image.");
    }

    private FetchedImage tryFetchImage(String url) throws IOException, InterruptedException {
        RawHttpResponse response = fetchBytes(url);
        if (response.statusCode() != 200 || response.body() == null || response.body().length == 0) {
            return null;
        }
        String contentType = response.contentType();
        String lowerType = contentType.toLowerCase(Locale.ROOT);
        if (lowerType.startsWith("text/") || lowerType.contains("json") || lowerType.contains("xml")) {
            return null;
        }
        return new FetchedImage(response.body(), contentType, url);
    }

    private List<WebCoverResult> searchImdb(String query, ArtworkType type, int limit)
            throws IOException, InterruptedException {
        String encoded = encodeUrlParam(query);
        String url = "https://v3.sg.media-imdb.com/suggestion/x/" + encoded + ".json";
        String body = fetchString(url);
        Map<String, Object> root = SimpleJson.asObject(SimpleJson.parse(body));
        List<WebCoverResult> results = new ArrayList<>();
        for (Object item : SimpleJson.asArray(root.get("d"))) {
            if (results.size() >= limit) {
                break;
            }
            Map<String, Object> obj = SimpleJson.asObject(item);
            String id = SimpleJson.asString(obj.get("id"));
            if (id == null || !id.startsWith("tt")) {
                continue;
            }
            String qid = SimpleJson.asString(obj.get("qid"));
            if (qid != null && !qid.isBlank() && !matchesImdbType(qid, type)) {
                continue;
            }
            Map<String, Object> imageObj = SimpleJson.asObject(obj.get("i"));
            String imageUrl = SimpleJson.asString(imageObj.get("imageUrl"));
            if (imageUrl == null || imageUrl.isBlank()) {
                continue;
            }
            String title = SimpleJson.asString(obj.get("l"));
            if (title == null || title.isBlank()) {
                title = query;
            }
            Long year = SimpleJson.asLong(obj.get("y"));
            if (year != null && year > 0) {
                title = title + " (" + year + ")";
            }
            String thumb = buildImdbResizedUrl(imageUrl, "UX360");
            String full = buildImdbResizedUrl(imageUrl, "UX800");
            results.add(new WebCoverResult(title, "IMDb", thumb, full, imageUrl));
        }
        return results;
    }

    private boolean matchesImdbType(String qid, ArtworkType type) {
        return switch (type) {
            case FILM -> "movie".equals(qid) || "tvMovie".equals(qid) || "short".equals(qid);
            case SERIE -> "tvSeries".equals(qid) || "tvMiniSeries".equals(qid);
            case VIDEOGAME -> "videoGame".equals(qid);
            case BOOK -> false;
        };
    }

    private String buildImdbResizedUrl(String imageUrl, String sizeToken) {
        if (imageUrl.contains("_V1_")) {
            return imageUrl.replaceFirst("_V1_.*$", "_V1_" + sizeToken + "_.jpg");
        }
        return imageUrl;
    }

    private List<WebCoverResult> searchItunes(String query, String entity, String country, int limit)
            throws IOException, InterruptedException {
        String encoded = encodeUrlParam(query);
        String url = "https://itunes.apple.com/search?term=" + encoded
                + "&entity=" + entity
                + "&country=" + country
                + "&limit=" + limit;
        String body = fetchString(url);
        Map<String, Object> root = SimpleJson.asObject(SimpleJson.parse(body));
        List<WebCoverResult> results = new ArrayList<>();
        String source = "iTunes " + country;
        for (Object item : SimpleJson.asArray(root.get("results"))) {
            Map<String, Object> obj = SimpleJson.asObject(item);
            String artwork100 = SimpleJson.asString(obj.get("artworkUrl100"));
            if (artwork100 == null || artwork100.isBlank()) {
                continue;
            }
            String title = SimpleJson.asString(obj.get("trackName"));
            if (title == null || title.isBlank()) {
                title = SimpleJson.asString(obj.get("collectionName"));
            }
            if (title == null || title.isBlank()) {
                title = query;
            }
            String thumb = artwork100.replace("100x100bb", "300x300bb");
            String full = artwork100.replace("100x100bb", "600x600bb");
            results.add(new WebCoverResult(title, source, thumb, full, artwork100));
        }
        return results;
    }

    private List<WebCoverResult> searchTvMaze(String query, int limit)
            throws IOException, InterruptedException {
        String encoded = encodeUrlParam(query);
        String url = "https://api.tvmaze.com/search/shows?q=" + encoded;
        String body = fetchString(url);
        List<WebCoverResult> results = new ArrayList<>();
        for (Object item : SimpleJson.asArray(SimpleJson.parse(body))) {
            if (results.size() >= limit) {
                break;
            }
            Map<String, Object> entry = SimpleJson.asObject(item);
            Map<String, Object> show = SimpleJson.asObject(entry.get("show"));
            Map<String, Object> image = SimpleJson.asObject(show.get("image"));
            String medium = SimpleJson.asString(image.get("medium"));
            String original = SimpleJson.asString(image.get("original"));
            if ((medium == null || medium.isBlank()) && (original == null || original.isBlank())) {
                continue;
            }
            String title = SimpleJson.asString(show.get("name"));
            if (title == null || title.isBlank()) {
                title = query;
            }
            String thumb = (medium != null && !medium.isBlank()) ? medium : original;
            String full = (original != null && !original.isBlank()) ? original : medium;
            results.add(new WebCoverResult(title, "TVMaze", thumb, full, medium));
        }
        return results;
    }

    private List<WebCoverResult> searchOpenLibrary(String query, int limit)
            throws IOException, InterruptedException {
        String encoded = encodeUrlParam(query);
        String url = "https://openlibrary.org/search.json?q=" + encoded
                + "&limit=" + limit
                + "&fields=title,cover_i";
        String body = fetchString(url);
        Map<String, Object> root = SimpleJson.asObject(SimpleJson.parse(body));
        List<WebCoverResult> results = new ArrayList<>();
        for (Object item : SimpleJson.asArray(root.get("docs"))) {
            Map<String, Object> doc = SimpleJson.asObject(item);
            Long coverId = SimpleJson.asLong(doc.get("cover_i"));
            if (coverId == null || coverId <= 0) {
                continue;
            }
            String title = SimpleJson.asString(doc.get("title"));
            if (title == null || title.isBlank()) {
                title = query;
            }
            String thumb = "https://covers.openlibrary.org/b/id/" + coverId + "-M.jpg";
            String full = "https://covers.openlibrary.org/b/id/" + coverId + "-L.jpg";
            results.add(new WebCoverResult(title, "Open Library", thumb, full, thumb));
        }
        return results;
    }

    private List<WebCoverResult> searchGoogleBooks(String query, int limit)
            throws IOException, InterruptedException {
        String encoded = encodeUrlParam(query);
        String url = "https://www.googleapis.com/books/v1/volumes?q=" + encoded
                + "&maxResults=" + Math.min(limit, 20);
        String body = fetchString(url);
        Map<String, Object> root = SimpleJson.asObject(SimpleJson.parse(body));
        List<WebCoverResult> results = new ArrayList<>();
        for (Object item : SimpleJson.asArray(root.get("items"))) {
            if (results.size() >= limit) {
                break;
            }
            Map<String, Object> volume = SimpleJson.asObject(item);
            Map<String, Object> info = SimpleJson.asObject(volume.get("volumeInfo"));
            Map<String, Object> imageLinks = SimpleJson.asObject(info.get("imageLinks"));
            String thumbnail = SimpleJson.asString(imageLinks.get("thumbnail"));
            if (thumbnail == null || thumbnail.isBlank()) {
                thumbnail = SimpleJson.asString(imageLinks.get("smallThumbnail"));
            }
            if (thumbnail == null || thumbnail.isBlank()) {
                continue;
            }
            String httpsThumb = ensureHttps(thumbnail);
            String full = httpsThumb.replace("&edge=curl", "");
            String title = SimpleJson.asString(info.get("title"));
            if (title == null || title.isBlank()) {
                title = query;
            }
            results.add(new WebCoverResult(title, "Google Books", httpsThumb, full, httpsThumb));
        }
        return results;
    }

    private List<WebCoverResult> searchSteam(String query, int limit)
            throws IOException, InterruptedException {
        String encoded = encodeUrlParam(query);
        String url = "https://store.steampowered.com/api/storesearch/?term=" + encoded + "&l=spanish&cc=ES";
        String body = fetchString(url);
        Map<String, Object> root = SimpleJson.asObject(SimpleJson.parse(body));
        List<WebCoverResult> results = new ArrayList<>();
        for (Object item : SimpleJson.asArray(root.get("items"))) {
            if (results.size() >= limit) {
                break;
            }
            Map<String, Object> obj = SimpleJson.asObject(item);
            Long appId = SimpleJson.asLong(obj.get("id"));
            String tiny = SimpleJson.asString(obj.get("tiny_image"));
            if (appId == null || appId <= 0) {
                continue;
            }
            String title = SimpleJson.asString(obj.get("name"));
            if (title == null || title.isBlank()) {
                title = query;
            }
            String vertical = "https://shared.cloudflare.steamstatic.com/store_item_assets/steam/apps/"
                    + appId + "/library_600x900.jpg";
            String header = "https://shared.cloudflare.steamstatic.com/store_item_assets/steam/apps/"
                    + appId + "/header.jpg";
            String fallback = (tiny != null && !tiny.isBlank()) ? tiny : header;
            results.add(new WebCoverResult(title, "Steam", vertical, vertical, fallback));
        }
        return results;
    }

    private List<WebCoverResult> searchWikipedia(String query, String lang, int limit)
            throws IOException, InterruptedException {
        String encoded = encodeUrlParam(query);
        String url = "https://" + lang + ".wikipedia.org/w/api.php?action=query"
                + "&generator=search&gsrsearch=" + encoded
                + "&gsrlimit=" + limit
                + "&prop=pageimages&piprop=thumbnail&pithumbsize=500&format=json";
        String body = fetchString(url);
        Map<String, Object> root = SimpleJson.asObject(SimpleJson.parse(body));
        Map<String, Object> queryObj = SimpleJson.asObject(root.get("query"));
        Map<String, Object> pages = SimpleJson.asObject(queryObj.get("pages"));
        String sourceLabel = "Wikipedia " + lang.toUpperCase(Locale.ROOT);
        List<WebCoverResult> results = new ArrayList<>();
        for (Object pageVal : pages.values()) {
            Map<String, Object> page = SimpleJson.asObject(pageVal);
            Map<String, Object> thumbObj = SimpleJson.asObject(page.get("thumbnail"));
            String sourceUrl = SimpleJson.asString(thumbObj.get("source"));
            if (sourceUrl == null || sourceUrl.isBlank()) {
                continue;
            }
            String title = SimpleJson.asString(page.get("title"));
            if (title == null || title.isBlank()) {
                title = query;
            }
            results.add(new WebCoverResult(title, sourceLabel, sourceUrl, sourceUrl, null));
        }
        return results;
    }

    private String encodeUrlParam(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private String ensureHttps(String url) {
        if (url.startsWith("http://")) {
            return "https://" + url.substring("http://".length());
        }
        return url;
    }

    private String fetchString(String url) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(TIMEOUT)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .GET()
                .build();
        HttpResponse<String> response = SHARED_CLIENT.send(
                request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != 200) {
            throw new IOException("HTTP " + response.statusCode() + " response while querying covers.");
        }
        return response.body();
    }

    private RawHttpResponse fetchBytes(String url) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(TIMEOUT)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "image/*,*/*;q=0.8")
                .GET()
                .build();
        HttpResponse<InputStream> response = SHARED_CLIENT.send(request, HttpResponse.BodyHandlers.ofInputStream());
        String contentType = response.headers().firstValue("Content-Type").orElse("");
        try (InputStream body = response.body()) {
            if (response.statusCode() != 200) {
                return new RawHttpResponse(response.statusCode(), contentType, new byte[0]);
            }
            var contentLength = response.headers().firstValueAsLong("Content-Length");
            if (contentLength.isPresent() && contentLength.getAsLong() > MAX_IMAGE_BYTES) {
                throw new IOException("Image exceeds maximum allowed size (20 MB).");
            }
            byte[] bytes = readBoundedBytes(body, MAX_IMAGE_BYTES);
            return new RawHttpResponse(response.statusCode(), contentType, bytes);
        }
    }

    private static byte[] readBoundedBytes(InputStream in, long maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[READ_BUFFER_SIZE];
        long total = 0L;
        int read;
        while ((read = in.read(buffer)) != -1) {
            total += read;
            if (total > maxBytes) {
                throw new IOException("Image exceeds maximum allowed size (20 MB).");
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private void addAllUnique(Map<String, WebCoverResult> target, List<WebCoverResult> items, int maxTotal) {
        for (WebCoverResult item : items) {
            if (target.size() >= maxTotal) {
                break;
            }
            String key = item.fullUrl() != null ? item.fullUrl() : item.thumbnailUrl();
            if (key != null && !key.isBlank()) {
                target.putIfAbsent(key, item);
            }
        }
    }

    private String detectExtension(String contentType, String url) {
        String ct = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
        if (ct.contains("image/png")) {
            return ".png";
        }
        if (ct.contains("image/webp")) {
            return ".webp";
        }
        if (ct.contains("image/gif")) {
            return ".gif";
        }
        if (ct.contains("image/jpeg") || ct.contains("image/jpg")) {
            return ".jpg";
        }
        if (url != null) {
            String lower = url.toLowerCase(Locale.ROOT);
            int queryIdx = lower.indexOf('?');
            if (queryIdx >= 0) {
                lower = lower.substring(0, queryIdx);
            }
            if (lower.endsWith(".png")) {
                return ".png";
            }
            if (lower.endsWith(".webp")) {
                return ".webp";
            }
            if (lower.endsWith(".gif")) {
                return ".gif";
            }
        }
        return ".jpg";
    }
}
