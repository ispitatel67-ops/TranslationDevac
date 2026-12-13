package com.devac.translation.voice;

import com.devac.translation.TranslationDevacClient;
import com.devac.translation.ai.Languages;
import com.devac.translation.ai.LiveTranslateSession;
import com.devac.translation.config.ModConfig;
import de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent;
import de.maxhenkel.voicechat.api.events.ClientSoundEvent;
import de.maxhenkel.voicechat.api.events.MergeClientSoundEvent;
import net.minecraft.client.Minecraft;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class TranslationManager {
    public static final TranslationManager INSTANCE = new TranslationManager();
    private static final int MAX_SPEAKERS = 8; // защита от лишних расходов

    private volatile LiveTranslateSession outgoing;
    private int ticks; // только поток таймера
    private short[] injected; // используется только потоком микрофона
    private final Map<UUID, Speaker> speakers = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> ownChannels = new ConcurrentHashMap<>();

    private TranslationManager() {
        ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "TranslationDevac");
            t.setDaemon(true);
            return t;
        });
        timer.scheduleAtFixedRate(this::safeTick, 10, 10, TimeUnit.MILLISECONDS);
    }

    /* ---------- настройки ---------- */

    private static String voiceTarget() {
        ModConfig c = ModConfig.get();
        String from = c.voiceFrom.isEmpty()
                ? Minecraft.getInstance().getLanguageManager().getSelected() : c.voiceFrom;
        String target = Languages.toModelCode(c.voiceTo);
        return target == null || c.voiceTo.equals(from) ? null : target;
    }

    private static String listenTarget() {
        ModConfig c = ModConfig.get();
        if (c.listenFrom.isEmpty() || c.listenFrom.equals(c.listenTo)) return null;
        return Languages.toModelCode(c.listenTo);
    }

    private static LiveTranslateSession open(String target) {
        String key = ModConfig.get().resolvedApiKey();
        return key.isEmpty() ? null : new LiveTranslateSession(key, ModConfig.get().model, target);
    }

    public synchronized void reset() {
        if (outgoing != null) outgoing.close();
        outgoing = null;
        speakers.values().forEach(Speaker::close);
        speakers.clear();
        ownChannels.clear();
    }

    /* ---------- моя речь ---------- */

    public void onMerge(MergeClientSoundEvent event) {
        injected = null;
        LiveTranslateSession s = outgoing;
        if (s == null || voiceTarget() == null) return;
        if (event.getVoicechat().isMuted() || event.getVoicechat().isDisabled()) {
            s.output.clear();
            return;
        }
        short[] frame = s.output.poll();
        if (frame != null) {
            injected = frame;
            event.mergeAudio(frame);
        }
    }

    public void onMicrophone(ClientSoundEvent event) {
        short[] translated = injected;
        injected = null;
        String target = voiceTarget();
        short[] raw = event.getRawAudio();
        if (target == null || raw == null) return;

        LiveTranslateSession s = outgoing;
        if (s == null || s.closed() || s.failedLongAgo()) {
            LiveTranslateSession fresh = open(target);
            if (fresh != null && s != null) s.close();
            outgoing = s = fresh;
        }
        // Переводчик недоступен: пропускаем оригинальный голос
        if (s == null || !s.usable()) return;

        // Вычитаем уже подмешанный перевод, чтобы не переводить его по кругу
        short[] mic = raw.clone();
        long energy = 0;
        for (int i = 0; i < mic.length; i++) {
            if (translated != null && i < translated.length) {
                mic[i] = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, mic[i] - translated[i]));
            }
            energy += Math.abs(mic[i]);
        }
        if (translated == null || energy / Math.max(1, mic.length) > 100) s.send(mic);

        if (translated != null) event.setRawAudio(translated);
        else event.cancel();
    }

    /* ---------- чужая речь ---------- */

    public void onReceive(ClientReceiveSoundEvent event) {
        if (ownChannels.containsKey(event.getId())) return; // это наш собственный перевод
        String target = listenTarget();
        short[] raw = event.getRawAudio();
        if (target == null || raw == null || raw.length == 0) return;

        Speaker speaker = speakers.get(event.getId());
        if (speaker == null || speaker.session.closed() || speaker.session.failedLongAgo()) {
            synchronized (this) {
                if (speaker != null) speaker.close();
                else if (speakers.size() >= MAX_SPEAKERS) return;
                LiveTranslateSession session = open(target);
                if (session == null) return;
                speaker = new Speaker(session);
                ownChannels.put(speaker.channelId, true);
                speakers.put(event.getId(), speaker);
            }
        }
        if (!speaker.session.usable()) return; // слышим оригинал

        speaker.update(event);
        speaker.session.send(raw);
        event.setRawAudio(new short[raw.length]); // глушим оригинал
    }

    /* ---------- таймер ---------- */

    private void safeTick() {
        try {
            long now = System.currentTimeMillis();
            boolean slow = ++ticks % 10 == 0; // каждые 100 мс
            LiveTranslateSession out = outgoing;
            if (out != null && slow) out.tick();
            speakers.entrySet().removeIf(entry -> {
                Speaker s = entry.getValue();
                if (slow) s.session.tick();
                s.play();
                if (now - s.lastUsed > 60_000) {
                    s.close();
                    ownChannels.remove(s.channelId);
                    return true;
                }
                return false;
            });
        } catch (RuntimeException e) {
            TranslationDevacClient.LOG.warn("Ошибка таймера", e);
        }
    }
}
