package org.bitcrow.blackytv.stream;

import org.bitcrow.blackytv.config.Settings;
import org.bitcrow.blackytv.tv.PlacedTv;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public final class TvDirectory {

    public static final int UNREACHABLE = 0;

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private record Snapshot(String address, List<PlacedTv> tvs) {
    }

    private static volatile Snapshot snapshot = new Snapshot("", List.of());

    private TvDirectory() {
    }

    public static List<PlacedTv> all() {
        return snapshot.tvs();
    }

    public static PlacedTv find(String channel, String name) {
        for (PlacedTv tv : all()) if (tv.channel().equals(channel) && tv.name().equals(name)) return tv;
        return null;
    }

    public static boolean open(String world) {
        String address = Settings.relay + "/tvs/" + world;
        if (snapshot.address().equals(address)) return false;
        replace(null, new Snapshot(address, List.of()));
        return true;
    }

    public static void refresh() {
        String address = snapshot.address();
        send(address, "GET", "").thenAccept(response -> {
            if (response.statusCode() == 200)
                replace(address, new Snapshot(address, response.body().lines().map(PlacedTv::parse).toList()));
        }).exceptionally(error -> null);
    }

    public static CompletableFuture<Integer> save(PlacedTv tv) {
        return change(tv, "POST", tv.position());
    }

    public static CompletableFuture<Integer> delete(PlacedTv tv) {
        return change(tv, "DELETE", "");
    }

    private static CompletableFuture<Integer> change(PlacedTv tv, String method, String body) {
        return send(snapshot.address() + "/" + tv.channel() + "/" + tv.name(), method, body)
                .thenApply(response -> {
                    if (response.statusCode() == 204) refresh();
                    return response.statusCode();
                })
                .exceptionally(error -> UNREACHABLE);
    }

    private static synchronized void replace(String expected, Snapshot next) {
        if (expected == null || expected.equals(snapshot.address())) snapshot = next;
    }

    private static CompletableFuture<HttpResponse<String>> send(String address, String method, String body) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(address)).timeout(TIMEOUT)
                    .header("X-Key", method.equals("GET") ? "" : Settings.password)
                    .method(method, HttpRequest.BodyPublishers.ofString(body)).build();
            return Http.CLIENT.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        } catch (IllegalArgumentException e) {
            return CompletableFuture.failedFuture(e);
        }
    }
}
