package dev.sited;

import com.google.gson.Gson;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

// Owned by the Swing thread. Discard callbacks after opt-out, server changes or shutdown.
final class Feed
{
    private static final MediaType JSON = MediaType.get("application/json");
    private final Set<Call> active = new HashSet<>();
    private final OkHttpClient http;
    private final Gson gson;
    private final HttpUrl url;
    private final boolean live;
    private boolean confirmed;

    Feed(OkHttpClient base, Gson gson, String origin)
    {
        HttpUrl server = HttpUrl.parse(origin);
        if (server == null || !server.username().isEmpty() || !server.password().isEmpty() ||
            !server.encodedPath().equals("/") || server.query() != null || server.fragment() != null ||
            !(server.isHttps() || server.host().equals("127.0.0.1")))
        {
            throw new IllegalArgumentException("Use an HTTPS origin or local loopback");
        }
        this.url = server.resolve("/v1/sightings");
        this.live = server.equals(HttpUrl.parse(SitedConfig.LIVE));
        this.http = base.newBuilder().retryOnConnectionFailure(false).followRedirects(false)
            .callTimeout(5, TimeUnit.SECONDS).build();
        this.gson = gson;
    }

    boolean live() { return live; }

    void read(Consumer<Sighting[]> done)
    {
        execute(new Request.Builder().url(url).header("Cache-Control", "no-cache").build(), response -> {
            if (response.code() != 200 || response.body().source().request(32769)) return null;
            Sighting[] rows = gson.fromJson(response.body().string(), Sighting[].class);
            if (rows == null || rows.length > 100) return null;
            for (Sighting row : rows) if (row == null || !row.valid()) return null;
            return rows;
        }, rows -> {
            if (rows != null && !confirmed)
            {
                confirmed = true;
                org.slf4j.LoggerFactory.getLogger(Feed.class).info("Sighted received first feed response ({})",
                    live() ? "live" : "custom");
            }
            done.accept(rows);
        });
    }

    void share(Sighting row, Consumer<Integer> done)
    {
        RequestBody body = RequestBody.create(JSON, gson.toJson(row));
        execute(new Request.Builder().url(url).post(body).build(), Response::code, done);
    }

    // Only the dedicated Sighted connection calls this. Management keys never go to custom feed servers.
    void pet(PetSharing.Request request, Consumer<Integer> done)
    {
        RequestBody body = RequestBody.create(JSON, gson.toJson(request));
        execute(new Request.Builder().url(url.resolve("/v1/pets")).post(body).build(), response -> {
            if (response.code() == 409) return -1;
            if (response.code() != 200 || response.body().source().request(12)) return null;
            String value = response.body().string();
            return value.matches("0|[1-9][0-9]{0,8}") ? Integer.valueOf(value) : null;
        }, done);
    }

    private interface Decoder<T> { T decode(Response response) throws IOException; }

    private <T> void execute(Request request, Decoder<T> decoder, Consumer<T> done)
    {
        Call call = http.newCall(request);
        active.add(call);
        call.enqueue(new Callback()
        {
            private void complete(T result)
            {
                SwingUtilities.invokeLater(() -> {
                    if (active.remove(call)) done.accept(result);
                });
            }

            @Override
            public void onFailure(Call failed, IOException ex) { complete(null); }

            @Override
            public void onResponse(Call finished, Response response)
            {
                try (Response closeable = response)
                {
                    complete(decoder.decode(closeable));
                }
                catch (IOException | RuntimeException ex)
                {
                    complete(null);
                }
            }
        });
    }

    void close()
    {
        for (Call call : active) call.cancel();
        active.clear();
    }
}
