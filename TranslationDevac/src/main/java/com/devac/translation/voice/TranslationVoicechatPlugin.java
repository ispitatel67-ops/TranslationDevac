package com.devac.translation.voice;

import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent;
import de.maxhenkel.voicechat.api.events.ClientSoundEvent;
import de.maxhenkel.voicechat.api.events.ClientVoicechatConnectionEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MergeClientSoundEvent;

public class TranslationVoicechatPlugin implements VoicechatPlugin {
    @Override
    public String getPluginId() {
        return "translationdevac";
    }

    @Override
    public void initialize(VoicechatApi api) {
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        TranslationManager m = TranslationManager.INSTANCE;
        registration.registerEvent(MergeClientSoundEvent.class, m::onMerge);
        registration.registerEvent(ClientSoundEvent.class, m::onMicrophone);
        registration.registerEvent(ClientReceiveSoundEvent.EntitySound.class, m::onReceive);
        registration.registerEvent(ClientReceiveSoundEvent.LocationalSound.class, m::onReceive);
        registration.registerEvent(ClientReceiveSoundEvent.StaticSound.class, m::onReceive);
        registration.registerEvent(ClientVoicechatConnectionEvent.class, e -> {
            if (!e.isConnected()) m.reset();
        });
    }
}
