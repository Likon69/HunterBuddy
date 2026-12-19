package com.hunterbuddy.pet;

import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

final class PetSfxVoice extends AbstractSoundInstance {
    PetSfxVoice(SoundEvent event) {
        super(event, SoundSource.UI, SoundInstance.createUnseededRandom());
        attenuation = Attenuation.NONE;
        relative = true;
    }

    void configure(float volume, float pitch) {
        this.volume = volume;
        this.pitch = pitch;
    }
}
