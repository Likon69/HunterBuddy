package com.hunterbuddy.behavior.hunter.map.xaero;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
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
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) return "no-world";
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
        RegistryKey<World> custom = world().getCustomDimensionId();
        try { return new Saved(custom == null ? null : custom.getValue().toString(), fields.attached().getBoolean(null)); }
        catch (ReflectiveOperationException ex) { throw new IllegalStateException(ex); }
    }

    private static MapProcessor processor() { return WorldMapSession.getCurrentSession().getMapProcessor(); }

    private static MapWorld world() { return processor().getMapWorld(); }

    private static RegistryKey<World> key(String value) { return value == null ? null : RegistryKey.of(RegistryKeys.WORLD, Identifier.of(value)); }

    @Override
    public Object show(Object origin, HunterXaeroTarget target, String viewedKey) {
        MinecraftClient client = MinecraftClient.getInstance();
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
            client.setScreen(opened);
            return opened;
        } catch (ReflectiveOperationException ex) { throw new IllegalStateException(ex); }
    }

    @Override
    public Object current() { return MinecraftClient.getInstance().currentScreen; }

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
    public void leave(Object origin) { MinecraftClient.getInstance().setScreen((Screen) origin); }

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
