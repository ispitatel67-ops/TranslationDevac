package com.devac.translation.ai;

import com.devac.translation.TranslationDevacClient;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Base64;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

/** Один поток речи -> один WebSocket к Gemini Live Translate. */
public class LiveTranslateSession implements WebSocket.Listener {
    private enum State { CONNECTING, READY, CLOSED, FAILED }

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final String URL = "wss://generativelanguage.googleapis.com/ws/"
            + "google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=";
    private static final int CHUNK = 3200; // 100 мс при 16 кГц

    public final FrameQueue output = new FrameQueue();

    private final String model;
    private final String target;
    private final ByteArrayOutputStream input = new ByteArrayOutputStream();
    private final ArrayDeque<String> pending = new ArrayDeque<>();
    private final ByteArrayOutputStream binary = new ByteArrayOutputStream();
    private final StringBuilder text = new StringBuilder();

    private volatile State state = State.CONNECTING;
    private WebSocket socket;
    private CompletableFuture<?> sendChain = CompletableFuture.completedFuture(null);
    private long lastInput;
    private int silenceLeft;
    private final long created = System.currentTimeMillis();

    public LiveTranslateSession(String apiKey, String model, String target) {
        this.model = model;
        this.target = target;
        HTTP.newWebSocketBuilder()
                .buildAsync(URI.create(URL + URLEncoder.encode(apiKey, StandardCharsets.UTF_8)), this)
                .exceptionally(e -> {
                    // В сообщении ошибки может быть URL с ключом, поэтому пишем только тип
                    TranslationDevacClient.LOG.error("Нет подключения к переводчику: {}", e.getClass().getSimpleName());
                    state = State.FAILED;
                    return null;
                });
    }

    public boolean usable() {
        if (state == State.CONNECTING && System.currentTimeMillis() - created > 10_000) state = State.FAILED;
        return state == State.CONNECTING || state == State.READY;
    }

    public boolean failedLongAgo() {
        return state == State.FAILED && System.currentTimeMillis() - created > 15_000;
    }

    public boolean closed() {
        return state == State.CLOSED;
    }

    public synchronized void send(short[] pcm48) {
        byte[] data = Pcm.downsample48to16(pcm48);
        input.write(data, 0, data.length);
        lastInput = System.currentTimeMillis();
        silenceLeft = 25;
        if (input.size() >= CHUNK) flushInput();
    }

    /** Вызывается каждые 100 мс: досылает остаток и тишину, чтобы модель закончила фразу. */
    public synchronized void tick() {
        if (silenceLeft > 0 && System.currentTimeMillis() - lastInput > 200) {
            if (input.size() > 0) flushInput();
            else sendAudio(new byte[CHUNK]);
            silenceLeft--;
        }
    }

    private void flushInput() {
        sendAudio(input.toByteArray());
        input.reset();
    }

    private void sendAudio(byte[] data) {
        JsonObject audio = new JsonObject();
        audio.addProperty("data", Base64.getEncoder().encodeToString(data));
        audio.addProperty("mimeType", "audio/pcm;rate=16000");
        JsonObject realtime = new JsonObject();
        realtime.add("audio", audio);
        JsonObject message = new JsonObject();
        message.add("realtimeInput", realtime);

        if (state == State.READY) {
            enqueue(message.toString());
        } else if (state == State.CONNECTING) {
            pending.add(message.toString());
            if (pending.size() > 100) pending.poll();
        }
    }

    private synchronized void enqueue(String message) {
        WebSocket ws = socket;
        if (ws == null) return;
        sendChain = sendChain.thenCompose(v -> ws.sendText(message, true)).whenComplete((v, e) -> {
            if (e != null) state = State.CLOSED;
        });
    }

    public synchronized void close() {
        state = State.CLOSED;
        output.clear();
        if (socket != null) socket.abort();
    }

    @Override
    public void onOpen(WebSocket ws) {
        synchronized (this) {
            if (state == State.CLOSED || state == State.FAILED) {
                ws.abort();
                return;
            }
            socket = ws;
        }
        JsonObject translation = new JsonObject();
        translation.addProperty("targetLanguageCode", target);
        translation.addProperty("echoTargetLanguage", true);
        JsonArray modalities = new JsonArray();
        modalities.add("AUDIO");
        JsonObject generation = new JsonObject();
        generation.add("responseModalities", modalities);
        generation.add("translationConfig", translation);
        JsonObject setup = new JsonObject();
        setup.addProperty("model", "models/" + model);
        setup.add("generationConfig", generation);
        JsonObject message = new JsonObject();
        message.add("setup", setup);
        enqueue(message.toString());
        ws.request(1);
    }

    @Override
    public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
        text.append(data);
        if (last) {
            handle(text.toString());
            text.setLength(0);
        }
        ws.request(1);
        return null;
    }

    @Override
    public CompletionStage<?> onBinary(WebSocket ws, ByteBuffer data, boolean last) {
        byte[] part = new byte[data.remaining()];
        data.get(part);
        binary.write(part, 0, part.length);
        if (last) {
            handle(binary.toString(StandardCharsets.UTF_8));
            binary.reset();
        }
        ws.request(1);
        return null;
    }

    private void handle(String json) {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            if (root.has("setupComplete")) {
                synchronized (this) {
                    if (state != State.CONNECTING) return;
                    state = State.READY;
                    pending.forEach(this::enqueue);
                    pending.clear();
                }
            }
            if (root.has("goAway")) state = State.CLOSED; // сессия истекает, будет создана новая
            JsonObject content = root.getAsJsonObject("serverContent");
            if (content == null || !content.has("modelTurn")) return;
            for (JsonElement part : content.getAsJsonObject("modelTurn").getAsJsonArray("parts")) {
                JsonObject inline = part.getAsJsonObject().getAsJsonObject("inlineData");
                if (inline != null) {
                    byte[] audio = Base64.getDecoder().decode(inline.get("data").getAsString());
                    output.push(Pcm.upsample24to48(audio));
                }
            }
        } catch (RuntimeException e) {
            TranslationDevacClient.LOG.warn("Непонятный ответ переводчика", e);
        }
    }

    @Override
    public CompletionStage<?> onClose(WebSocket ws, int code, String reason) {
        TranslationDevacClient.LOG.info("Переводчик закрыл соединение: {} {}", code, reason);
        state = state == State.READY ? State.CLOSED : State.FAILED;
        return null;
    }

    @Override
    public void onError(WebSocket ws, Throwable error) {
        TranslationDevacClient.LOG.warn("Ошибка переводчика: {}", error.getClass().getSimpleName());
        state = State.FAILED;
    }
}
