package com.hunterbuddy.behavior.hunter.map.xaero;

import java.lang.reflect.Field;

record HunterXaeroFields(Field cameraX, Field cameraZ, Field reset, Field destination, Field attached) {
    static HunterXaeroFields of(Class<?> screen) throws NoSuchFieldException {
        Field x = field(screen, "cameraX");
        Field z = field(screen, "cameraZ");
        Field reset = field(screen, "shouldResetCameraPos");
        Field destination = field(screen, "cameraDestination");
        Field attached = field(screen, "attachedCamera");
        return new HunterXaeroFields(x, z, reset, destination, attached);
    }

    private static Field field(Class<?> screen, String name) throws NoSuchFieldException {
        Field field = screen.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
