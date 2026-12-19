package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.scale.HunterMapTooltip;
import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterJournal;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasPlan;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterScreenBox;
import com.hunterbuddy.behavior.hunter.map.controls.HunterMapFooterBar;
import com.hunterbuddy.behavior.hunter.map.controls.HunterMapMouse;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

final class HunterMapStatusBar {
    private static final int MARGIN = HunterMapLayout.MARGIN;

    private static final long REFRESH_NANOS = 200_000_000L;
    private List<String> cached = List.of();
    private String summary = "";
    private List<Component> tooltip = List.of();
    private long refreshed;
    private HunterAtlas sampledAtlas;
    private boolean censored;
    private final Screen screen;
    private final Supplier<Font> text;
    private final String server;
    private final HunterMapBranchSelection selection;
    private final HunterMapFooterBar footer;

    HunterMapStatusBar(Screen screen, Supplier<Font> text, String server, HunterMapBranchSelection selection, HunterMapFooterBar footer) {
        this.footer = footer;
        this.screen = screen;
        this.text = text;
        this.server = server;
        this.selection = selection;
    }

    void refresh(HunterAtlas atlas) {
        long now = System.nanoTime();
        if (now - refreshed < REFRESH_NANOS && !cached.isEmpty() && sampledAtlas == atlas && censored == CoordinateCensor.active()) return;
        sampledAtlas = atlas;
        censored = CoordinateCensor.active();
        cached = build(atlas);
        summary = String.join(" | ", cached);
        tooltip = cached.stream().map(line -> (Component) Component.literal(line)).toList();
        refreshed = now;
    }

    private List<String> build(HunterAtlas atlas) {
        String selected = selection.ids().isEmpty() ? "" : String.format(Locale.ROOT, "%d branches, %.1f chunks", selection.ids().size(),
            selection.lengths().values().stream().mapToDouble(Double::doubleValue).sum());
        HunterSelectionView.View shown = HunterSelectionView.shown(server);
        List<String> lines = new ArrayList<>(HunterMapFooterContent.lines(HunterJournal.get().tally().report(), atlas.plan(), selected, shown == null ? "" : shown.text()));
        if (atlas.terrain().loading()) lines.add(lines.size() - 1, "Loading terrain");
        if (atlas.unavailable()) lines.add(lines.size() - 1, "Map data unavailable");
        return List.copyOf(lines);
    }

    private int top() { return screen.height - HunterMapFooterBar.HEIGHT; }

    void draw(GuiGraphicsExtractor context, HunterMapMouse pointer, int dockWidth) {
        footer.draw(context, text.get(), screen.width, screen.height, HunterJournal.get().tally().report(),
            sampledAtlas == null ? HunterAtlasPlan.NONE : sampledAtlas.plan(), HunterLavaFlowSwitch.label() + " | " + HunterSeenPortalSwitch.label() + " | " + HunterTrailKindSwitch.label(), pointer, dockWidth);
    }

    boolean click(MouseButtonEvent click) { return footer.click(click, screen.height); }

    HunterScreenBox dock(int height) { return footer.dock(screen.height, height); }

    void tooltip(GuiGraphicsExtractor context, HunterMapMouse pointer) {
        if (pointer.y() >= top() && pointer.y() < screen.height) HunterMapTooltip.show(text.get(), tooltip, pointer.x(), pointer.y());
    }
}
