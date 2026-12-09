package dev.k27.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.k27.indicator.Indicator;
import net.fabricmc.loader.api.FabricLoader;
import org.lwjgl.input.Keyboard;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class K27Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public int openKey = Keyboard.KEY_CAPITAL;
    public boolean requireShift = true;
    /** 스윙 후 서버가 데미지를 인정할 때까지 기다리는 최대 틱 (핑이 높으면 늘리기) */
    public int confirmTimeoutTicks = 8;
    public List<Indicator> indicators = new ArrayList<Indicator>();

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("k27.json");
    }

    public static K27Config load() {
        try {
            Path p = path();
            if (Files.exists(p)) {
                K27Config c = GSON.fromJson(new String(Files.readAllBytes(p), StandardCharsets.UTF_8), K27Config.class);
                if (c != null && c.indicators != null) {
                    // Migrate the former default (right Shift) to Shift + Caps Lock.
                    if (c.openKey == Keyboard.KEY_RSHIFT) {
                        c.openKey = Keyboard.KEY_CAPITAL;
                        c.requireShift = true;
                        c.save();
                    }
                    return c;
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        K27Config c = defaults();
        c.save();
        return c;
    }

    public static K27Config defaults() {
        K27Config c = new K27Config();
        Indicator dealt = new Indicator();
        dealt.name = "Dealt"; dealt.source = Indicator.Source.DEALT; dealt.x = 20; dealt.y = 90;
        dealt.labelMode = Indicator.LabelMode.DELTA; dealt.ruler = true;
        Indicator taken = new Indicator();
        taken.name = "Taken"; taken.source = Indicator.Source.TAKEN; taken.x = 20; taken.y = 130;
        taken.labelMode = Indicator.LabelMode.DELTA;
        c.indicators.add(dealt);
        c.indicators.add(taken);
        return c;
    }

    public void save() {
        try {
            Files.write(path(), GSON.toJson(this).getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
