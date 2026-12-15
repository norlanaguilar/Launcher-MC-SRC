package com.pendejos.recuerdos.config;

import net.minecraftforge.common.ForgeConfigSpec;

public class RecuerdosConfig {
    public static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();
    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.ConfigValue<String> SUPABASE_URL;
    public static final ForgeConfigSpec.ConfigValue<String> SUPABASE_KEY;
    public static final ForgeConfigSpec.ConfigValue<String> MICROPHONE_NAME;
    public static final ForgeConfigSpec.IntValue VIDEO_DURATION_SECONDS;
    public static final ForgeConfigSpec.IntValue VIDEO_FPS;
    public static final ForgeConfigSpec.BooleanValue RECORD_GAME_AUDIO;
    public static final ForgeConfigSpec.BooleanValue RECORD_MICROPHONE;

    static {
        BUILDER.push("Recuerdos");

        SUPABASE_URL = BUILDER
                .comment("URL del proyecto de Supabase")
                .define("supabaseUrl", "https://vqgfhssumzuxukwbhiop.supabase.co");

        SUPABASE_KEY = BUILDER
                .comment("Publishable / Anon Key de Supabase")
                .define("supabaseKey", "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InZxZ2Zoc3N1bXp1eHVrd2JoaW9wIiwicm9sZSI6ImFub24iLCJpYXQiOjE3NjU2NTczMTUsImV4cCI6MjA4MTIzMzMxNX0.AkEa_NVtOrUaFIaD8CnSL18DO8G2kGfngUr8KIVAj2E");

        MICROPHONE_NAME = BUILDER
                .comment("Nombre del micrófono seleccionado (vacío = predeterminado del sistema)")
                .define("microphoneName", "");

        VIDEO_DURATION_SECONDS = BUILDER
                .comment("Duración máxima de grabación de video en segundos")
                .defineInRange("videoDurationSeconds", 10, 3, 30);

        VIDEO_FPS = BUILDER
                .comment("Fotogramas por segundo (FPS) al grabar video")
                .defineInRange("videoFps", 30, 15, 60);

        RECORD_GAME_AUDIO = BUILDER
                .comment("Capturar audio del juego y chat de voz (Simple Voice Chat / sistema)")
                .define("recordGameAudio", true);

        RECORD_MICROPHONE = BUILDER
                .comment("Capturar audio del micrófono local")
                .define("recordMicrophone", true);

        BUILDER.pop();
        SPEC = BUILDER.build();
    }
}
