package com.hunterbuddy.behavior.hunter.map.xaero;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import xaero.map.MapProcessor;
import xaero.map.WorldMapSession;
import xaero.map.gui.GuiMap;
import xaero.map.world.MapWorld;

final class HunterXaeroInstalled implements HunterXaeroLink {
    private HunterXaeroFields fields;

    HunterXaeroInstalled() {}

    HunterXaeroInstalled(HunterXaeroFields fields) { this.fields = fields; }

    @Override
    public String unavailable() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) return "no-world";
        WorldMapSession session = WorldMapSession.getCurrentSession();
        if (session == null || !session.isUsable() || session.getMapProcessor() == null || session.getMapProcessor().getMapWorld() == null) return "xaero-map-not-ready";
        if (fields == null) {
            try { fields = HunterXaeroFields.of(GuiMap.class); }
            catch (ReflectiveOperationException | RuntimeException | LinkageError ex) { return "xaero-fields-missing"; }
        }
        return null;
    }

    @Override
    public Saved saved() {
        ResourceKey<Level> custom = world().getCustomDimensionId();
        try { return new Saved(custom == null ? null : custom.identifier().toString(), fields.attached().getBoolean(null)); }
        catch (ReflectiveOperationException ex) { throw new IllegalStateException(ex); }
    }

    private static MapProcessor processor() { return WorldMapSession.getCurrentSession().getMapProcessor(); }

    private static MapWorld world() { return processor().getMapWorld(); }

    private static ResourceKey<Level> key(String value) { return value == null ? null : ResourceKey.create(Registries.DIMENSION, Identifier.parse(value)); }

    @Override
    public Object show(Object origin, HunterXaeroTarget target, String viewedKey) {
        Minecraft client = Minecraft.getInstance();
        try {
            world().setCustomDimensionId(key(viewedKey));
            processor().checkForWorldUpdate();
            fields.attached().setBoolean(null, false);
            GuiMap map = new GuiMap((Screen) origin, (Screen) origin, processor(), client.player);
            fields.cameraX().setDouble(map, target.blockX());
            fields.cameraZ().setDouble(map, target.blockZ());
            fields.reset().setBoolean(map, false);
            fields.destination().set(map, null);
            Screen opened = (Screen) (Object) map;
            client.gui.setScreen(opened);
            return opened;
        } catch (ReflectiveOperationException ex) { throw new IllegalStateException(ex); }
    }

    @Override
    public Object current() { return Minecraft.getInstance().gui.screen(); }

    @Override
    public boolean childOf(Object screen, Object member) {
        for (Class<?> type = screen.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (java.lang.reflect.Field field : type.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(field.getModifiers()) || !Screen.class.isAssignableFrom(field.getType())) continue;
                try {
                    field.setAccessible(true);
                    if (field.get(screen) == member) return true;
                } catch (ReflectiveOperationException | RuntimeException ex) { }
            }
        }
        return false;
    }

    @Override
    public void leave(Object origin) { Minecraft.getInstance().gui.setScreen((Screen) origin); }

    @Override
    public boolean restore(Saved saved) {
        if (fields == null) return false;
        try { fields.attached().setBoolean(null, saved.attachedCamera()); }
        catch (ReflectiveOperationException | RuntimeException | LinkageError ex) { return false; }
        try {
            WorldMapSession session = WorldMapSession.getCurrentSession();
            if (session == null || !session.isUsable() || session.getMapProcessor() == null) return false;
            world().setCustomDimensionId(key(saved.viewedKey()));
            processor().checkForWorldUpdate();
            return true;
        } catch (RuntimeException | LinkageError ex) { return false; }
    }
}
