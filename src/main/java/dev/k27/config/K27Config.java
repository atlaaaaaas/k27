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
    /** 전체 HUD 표시 스위치 (끄면 힛 추적은 계속하되 아무것도 그리지 않음) */
    public boolean hudEnabled = true;
    /** 에디터에서 드래그할 때 화면 가장자리/중앙/다른 레인에 스냅 */
    public boolean snap = true;
    public static final int MAX_LANES = 8;
    /** 트레이드 게이지를 한 번이라도 기본 추가했는지 (지운 뒤 다시 생기지 않게) */
    public boolean tradeGaugeAdded = false;
    /** 속도계를 한 번이라도 기본 추가했는지 */
    public boolean speedMeterAdded = false;
    /** 어드바이저를 한 번이라도 기본 추가했는지 */
    public boolean advisorAdded = false;
    /** 설정 마이그레이션 번호 (구버전 파일에는 없으므로 0) */
    public int configRev = 0;
    public static final int CURRENT_REV = 2;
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
                    c.sanitize();
                    // rev 1: 이전 버전이 자동으로 넣던 "6초 후 숨김"을 기본(항상 표시)으로 되돌림
                    if (c.configRev < 1) {
                        for (Indicator i : c.indicators) {
                            if (i.kind == Indicator.Kind.TRADE && i.idleHideSec == 6) i.idleHideSec = 0;
                        }
                        c.configRev = CURRENT_REV;
                        c.save();
                    }
                    // rev 2: 넉백 비중 기본값 30% -> 50% (직접 바꾼 값은 유지)
                    if (c.configRev < 2) {
                        for (Indicator i : c.indicators) {
                            if (i.kind == Indicator.Kind.TRADE && i.tradeKbPct == 30) i.tradeKbPct = 50;
                        }
                        c.configRev = CURRENT_REV;
                        c.save();
                    }
                    // 어드바이저: 이전 설정에는 없으므로 한 번만 추가 (지우면 다시 생기지 않음)
                    if (!c.advisorAdded) {
                        boolean has = false;
                        for (Indicator i : c.indicators) if (i.kind == Indicator.Kind.ADVISOR) has = true;
                        if (!has && c.indicators.size() < MAX_LANES) c.indicators.add(newAdvisor());
                        c.advisorAdded = true;
                        c.save();
                    }
                    // 속도계: 이전 설정에는 없으므로 한 번만 추가 (지우면 다시 생기지 않음)
                    if (!c.speedMeterAdded) {
                        boolean has = false;
                        for (Indicator i : c.indicators) if (i.kind == Indicator.Kind.SPEED) has = true;
                        if (!has && c.indicators.size() < MAX_LANES) c.indicators.add(newSpeedMeter());
                        c.speedMeterAdded = true;
                        c.save();
                    }
                    // 이전 버전 설정에는 트레이드 게이지가 없으므로 한 번만 추가
                    if (!c.tradeGaugeAdded) {
                        boolean has = false;
                        for (Indicator i : c.indicators) if (i.kind == Indicator.Kind.TRADE) has = true;
                        if (!has && c.indicators.size() < MAX_LANES) c.indicators.add(newGauge());
                        c.tradeGaugeAdded = true;
                        c.save();
                    }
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
        taken.name = "Taken"; taken.source = Indicator.Source.TAKEN; taken.x = 20; taken.y = 120;
        taken.labelMode = Indicator.LabelMode.DELTA;
        c.indicators.add(dealt);
        c.indicators.add(taken);
        c.indicators.add(newGauge());
        c.indicators.add(newSpeedMeter());
        c.indicators.add(newAdvisor());
        c.advisorAdded = true;
        c.tradeGaugeAdded = true;
        c.speedMeterAdded = true;
        c.configRev = CURRENT_REV;
        return c;
    }

    /** 트레이드/힛 타이밍 어드바이저 기본값: 조준점 바로 아래. 바가 가운데에 오도록 x 를 글자 영역의 절반만큼 민다 */
    public static Indicator newAdvisor() {
        Indicator a = new Indicator();
        a.kind = Indicator.Kind.ADVISOR;
        a.name = "Advisor";
        a.anchor = Indicator.Anchor.CENTER;
        a.length = 120; a.thickness = 9;
        a.x = a.textLen() / 2; a.y = 26;
        a.idleHideSec = 3;
        return a;
    }

    /**
     * XP바 스타일 속도계 기본값: 바닐라 경험치바 자리(182x5, 핫바 바로 위)에 놓인다.
     * 오른쪽에 글자 영역(64px)이 붙으므로 바가 가운데 오도록 x 를 (글자 영역 / 2)만큼 밀어준다.
     */
    public static Indicator newSpeedMeter() {
        Indicator s = new Indicator();
        s.kind = Indicator.Kind.SPEED;
        s.name = "Speed";
        s.anchor = Indicator.Anchor.BOTTOM_CENTER;
        s.x = s.textLen() / 2; s.y = -24;
        return s;
    }

    /** 트레이드 우세 게이지 기본값 */
    public static Indicator newGauge() {
        Indicator g = new Indicator();
        g.kind = Indicator.Kind.TRADE;
        g.name = "Trade";
        g.x = 20; g.y = 160;
        g.idleHideSec = 0; // 항상 표시 (교전 중이 아니면 중앙에 머묾)
        return g;
    }

    /** 잘못된 값 보정 */
    public void sanitize() {
        if (indicators == null) indicators = new ArrayList<Indicator>();
        for (int k = indicators.size() - 1; k >= 0; k--) {
            if (indicators.get(k) == null) indicators.remove(k); else indicators.get(k).sanitize();
        }
        while (indicators.size() > MAX_LANES) indicators.remove(indicators.size() - 1);
        confirmTimeoutTicks = Math.max(2, Math.min(40, confirmTimeoutTicks));
        if (openKey <= 0) openKey = Keyboard.KEY_CAPITAL;
    }

    public String toJson() { return GSON.toJson(this); }

    /** 에디터 실행취소용 스냅샷 복원 (실패하면 null) */
    public static K27Config fromJson(String json) {
        try {
            K27Config c = GSON.fromJson(json, K27Config.class);
            if (c != null) { c.sanitize(); return c; }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return null;
    }

    /** 레인 복제 */
    public static Indicator copyOf(Indicator i) {
        Indicator c = GSON.fromJson(GSON.toJson(i), Indicator.class);
        c.sanitize();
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
