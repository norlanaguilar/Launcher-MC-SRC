package com.pendejos.turboshaders.compat;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

public class OculusBridge {
    private static boolean initialized = false;
    private static MethodHandle shadowCheckHandle = null;

    private static void init() {
        if (initialized) return;
        initialized = true;
        String[] candidates = {
                "net.coderbot.iris.shadows.ShadowRenderingState",
                "net.irisshaders.iris.shadows.ShadowRenderingState"
        };
        for (String clsName : candidates) {
            try {
                Class<?> cls = Class.forName(clsName);
                shadowCheckHandle = MethodHandles.publicLookup().findStatic(
                        cls, "areShadowsCurrentlyBeingRendered", MethodType.methodType(boolean.class)
                );
                return;
            } catch (Throwable ignored) {}
        }
    }

    public static boolean isShadowPass() {
        if (!initialized) init();
        if (shadowCheckHandle == null) return false;
        try {
            return (boolean) shadowCheckHandle.invokeExact();
        } catch (Throwable ignored) {
            return false;
        }
    }
}
