package com.kykymberz.cloned.voice;

import com.kykymberz.cloned.Cloned;
import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStoppedEvent;

/** Точка входа в Simple Voice Chat. Мод находит этот класс сам по аннотации. */
@ForgeVoicechatPlugin
public class ClonedVoicePlugin implements VoicechatPlugin {
    @Override
    public String getPluginId() {
        return Cloned.MOD_ID;
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(VoicechatServerStartedEvent.class, event -> VoiceMimic.INSTANCE.setApi(event.getVoicechat()));
        registration.registerEvent(VoicechatServerStoppedEvent.class, event -> VoiceMimic.INSTANCE.setApi(null));
        registration.registerEvent(MicrophonePacketEvent.class, VoiceMimic.INSTANCE::onMicrophone);
    }
}
