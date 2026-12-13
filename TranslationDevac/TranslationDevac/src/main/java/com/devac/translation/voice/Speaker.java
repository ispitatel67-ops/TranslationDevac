package com.devac.translation.voice;

import com.devac.translation.ai.FrameQueue;
import com.devac.translation.ai.LiveTranslateSession;
import de.maxhenkel.voicechat.api.VoicechatClientApi;
import de.maxhenkel.voicechat.api.audiochannel.ClientAudioChannel;
import de.maxhenkel.voicechat.api.audiochannel.ClientEntityAudioChannel;
import de.maxhenkel.voicechat.api.audiochannel.ClientLocationalAudioChannel;
import de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

/** Переводчик и отдельный канал воспроизведения для одного собеседника. */
class Speaker {
    private static final long FRAME_NANOS = 20_000_000L;

    final UUID channelId = UUID.randomUUID();
    final LiveTranslateSession session;
    volatile long lastUsed = System.currentTimeMillis();

    private volatile ClientAudioChannel channel;
    private volatile boolean creating;
    private long nextFrame;

    Speaker(LiveTranslateSession session) {
        this.session = session;
    }

    /** Создаёт канал того же типа, что и оригинал, и обновляет его параметры. */
    void update(ClientReceiveSoundEvent event) {
        lastUsed = System.currentTimeMillis();
        VoicechatClientApi api = event.getVoicechat();

        if (event instanceof ClientReceiveSoundEvent.EntitySound entity) {
            if (channel instanceof ClientEntityAudioChannel c) {
                c.setDistance(entity.getDistance());
                c.setWhispering(entity.isWhispering());
            } else if (channel == null && !creating) {
                creating = true;
                UUID entityId = entity.getEntityId();
                float distance = entity.getDistance();
                Minecraft mc = Minecraft.getInstance();
                mc.execute(() -> {
                    Player player = mc.level == null ? null : mc.level.getPlayerByUUID(entityId);
                    if (player != null) {
                        ClientEntityAudioChannel c = api.createEntityAudioChannel(channelId, api.fromEntity(player));
                        c.setDistance(distance);
                        channel = c;
                    } else {
                        channel = api.createStaticAudioChannel(channelId);
                    }
                    creating = false;
                });
            }
        } else if (event instanceof ClientReceiveSoundEvent.LocationalSound location) {
            if (channel instanceof ClientLocationalAudioChannel c) {
                c.setLocation(location.getPosition());
            } else if (channel == null) {
                ClientLocationalAudioChannel c = api.createLocationalAudioChannel(channelId, location.getPosition());
                c.setDistance(location.getDistance());
                channel = c;
            }
        } else if (channel == null) {
            channel = api.createStaticAudioChannel(channelId);
        }
    }

    /** Отдаёт кадры в темпе реального времени с запасом в 40 мс. */
    void play() {
        ClientAudioChannel c = channel;
        if (c == null) return;
        long now = System.nanoTime();
        if (now - nextFrame > 0) nextFrame = now;
        while (nextFrame - now < 2 * FRAME_NANOS) {
            short[] frame = session.output.poll();
            if (frame == null || frame.length != FrameQueue.FRAME) return;
            c.play(frame);
            nextFrame += FRAME_NANOS;
            lastUsed = System.currentTimeMillis();
        }
    }

    void close() {
        session.close();
    }
}
