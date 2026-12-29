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
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

// Owned by the Swing thread. Discard callbacks after opt-out, server changes or shutdown.
final class Feed implements Delivery.Source
{
    private static final MediaType JSON = MediaType.get("application/json");
    private final Set<Call> active = new HashSet<>();
    private final OkHttpClient http;
    private final Gson gson;
    private final HttpUrl url;
    private final boolean live;
    private String validator;
    private long readGeneration;
    private WebSocket socket;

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
            .pingInterval(30, TimeUnit.SECONDS).callTimeout(5, TimeUnit.SECONDS).build();
        this.gson = gson;
    }

    public boolean live() { return live; }

    private static final class Snapshot
    {
        final Sighting[] rows;
        final String tag;

        Snapshot(Sighting[] rows, String tag)
        {
            this.rows = rows;
            this.tag = tag;
        }
    }

    void read(Consumer<Sighting[]> done)
    {
        validator = null;
        poll(done, () -> done.accept(null));
    }

    public void poll(Consumer<Sighting[]> done, Runnable unchanged)
    {
        long current = ++readGeneration;
        String previous = validator;
        Request.Builder request = new Request.Builder().url(url).header("Cache-Control", "no-cache");
        if (previous != null) request.header("If-None-Match", previous);
        execute(request.build(), response -> {
            String tag = response.header("ETag");
            if (response.code() == 304 && previous != null && previous.equals(tag))
                return new Snapshot(null, previous);
            if (response.code() != 200 || response.body().source().request(32769)) return null;
            Sighting[] rows = decode(response.body().string());
            if (rows == null) return null;
            return new Snapshot(rows, tag != null && tag.matches("W/\"[a-f0-9-]{36}\"") ? tag : null);
        }, snapshot -> {
            if (current != readGeneration) return;
            validator = snapshot == null ? null : snapshot.tag;
            if (snapshot != null && snapshot.rows == null) unchanged.run();
            else done.accept(snapshot == null ? null : snapshot.rows);
        });
    }

    private Sighting[] decode(String text)
    {
        if (text == null || text.length() > 32768) return null;
        try
        {
            Sighting[] rows = gson.fromJson(text, Sighting[].class);
            if (rows == null || rows.length > 100) return null;
            for (Sighting row : rows) if (row == null || !row.valid()) return null;
            return rows;
        }
        catch (RuntimeException invalid) { return null; }
    }

    public void listen(Consumer<Sighting[]> receive, Runnable lost)
    {
        stop();
        Request request = new Request.Builder().url(url.resolve("/v1/live")).build();
        socket = http.newWebSocket(request, new WebSocketListener()
        {
            @Override
            public void onMessage(WebSocket source, String text)
            {
                Sighting[] rows = decode(text);
                if (rows == null) { failed(source); return; }
                SwingUtilities.invokeLater(() -> {
                    if (socket != source) return;
                    validator = null;
                    receive.accept(rows);
                });
            }

            @Override public void onMessage(WebSocket source, okio.ByteString data) { failed(source); }
            @Override public void onClosing(WebSocket source, int code, String reason) { failed(source); }
            @Override public void onClosed(WebSocket source, int code, String reason) { failed(source); }
            @Override public void onFailure(WebSocket source, Throwable error, Response response) { failed(source); }

            private void failed(WebSocket source)
            {
                SwingUtilities.invokeLater(() -> {
                    if (socket != source) return;
                    stop();
                    lost.run();
                });
            }
        });
    }

    public void stop()
    {
        readGeneration++;
        WebSocket previous = socket;
        socket = null;
        if (previous != null) previous.cancel();
    }

    void flag(String id, Consumer<Integer> done)
    {
        RequestBody body = RequestBody.create(JSON, gson.toJson(java.util.Map.of("id", id)));
        execute(new Request.Builder().url(url.resolve("/v1/flags")).post(body).build(), Response::code, done);
    }

    void share(Sighting row, Consumer<Integer> done)
    {
        RequestBody body = RequestBody.create(JSON, gson.toJson(row));
        execute(new Request.Builder().url(url).post(body).build(), Response::code, done);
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
        stop();
        validator = null;
        for (Call call : active) call.cancel();
        active.clear();
    }
}
