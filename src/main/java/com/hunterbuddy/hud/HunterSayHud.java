package com.hunterbuddy.hud;

import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.behavior.hunter.say.HunterSay;
import com.hunterbuddy.hud.text.HudText;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.hud.HudElement;
import meteordevelopment.meteorclient.systems.hud.HudElementInfo;
import meteordevelopment.meteorclient.systems.hud.HudRenderer;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;

public class HunterSayHud extends HudElement {
    public static final HudElementInfo<HunterSayHud> INFO = new HudElementInfo<>(
        HunterBuddyAddon.HUD_GROUP, "hunter-say",
        "One line answering the chat viewers of HunterBot.",
        HunterSayHud::new);

    private static final String PREVIEW = "HunterBot: hi viewer_name";
    private static final double NANOS_PER_SECOND = 1_000_000_000.0;

    private final SettingGroup general = settings.getDefaultGroup();

    private final Setting<Double> seconds = general.add(new DoubleSetting.Builder()
        .name("seconds").description("How long a line stays on screen.")
        .defaultValue(8.0).min(1.0).max(60.0).sliderRange(2.0, 30.0).build());

    private final Setting<Double> scale = general.add(new DoubleSetting.Builder()
        .name("text-scale").description("Scale of the text.")
        .defaultValue(1.0).min(0.5).max(3.0).sliderRange(0.5, 2.0).build());

    private final Setting<Boolean> shadow = general.add(new BoolSetting.Builder()
        .name("text-shadow").description("Render shadow behind text.").defaultValue(true).build());

    private final Setting<SettingColor> color = general.add(new ColorSetting.Builder()
        .name("color").description("Text color.").defaultValue(new SettingColor(255, 255, 255, 255)).build());

    public HunterSayHud() {
        super(INFO);
    }

    @Override
    public void render(HudRenderer renderer) {
        String line = HunterSay.shown((long) (seconds.get() * NANOS_PER_SECOND));
        if (line == null && HudEditing.active()) line = PREVIEW;
        if (line == null) {
            setSize(0, 0);
            return;
        }
        double textScale = scale.get();
        setSize(HudText.textWidth(renderer, line, shadow.get(), textScale), HudText.textHeight(renderer, shadow.get(), textScale));
        HudText.text(renderer, line, x, y, color.get(), shadow.get(), textScale);
    }
}
