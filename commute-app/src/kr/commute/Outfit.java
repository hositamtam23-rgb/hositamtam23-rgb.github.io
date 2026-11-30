package kr.commute;

/** Feels-like temperature -> outfit advice. Pure logic so it can be tested off-device. */
public final class Outfit {
    private Outfit() {}

    public static String forFeelsLike(double c) {
        if (c >= 28) return "민소매, 반팔, 반바지, 린넨";
        if (c >= 23) return "반팔, 얇은 셔츠, 면바지";
        if (c >= 20) return "얇은 가디건, 긴팔 티, 면바지";
        if (c >= 17) return "얇은 니트, 맨투맨, 가디건";
        if (c >= 12) return "자켓, 가디건, 야상, 스타킹";
        if (c >= 9) return "트렌치코트, 야상, 니트";
        if (c >= 5) return "코트, 가죽자켓, 히트텍, 니트";
        return "패딩, 두꺼운 코트, 목도리, 장갑";
    }

    /** Advice for the colder end of the trip, plus an umbrella line when rain is likely. */
    public static String advice(double feelsA, double feelsB, int rainChanceMax) {
        String s = forFeelsLike(Math.min(feelsA, feelsB));
        if (rainChanceMax >= 50) s += "\n☂️ 비 올 확률 " + rainChanceMax + "% — 우산 챙기세요";
        else if (rainChanceMax >= 30) s += "\n🌂 비 올 확률 " + rainChanceMax + "% — 작은 우산 있으면 좋아요";
        return s;
    }

    public static String weatherName(int code) {
        if (code == 0) return "맑음";
        if (code <= 2) return "구름 조금";
        if (code == 3) return "흐림";
        if (code == 45 || code == 48) return "안개";
        if (code >= 51 && code <= 57) return "이슬비";
        if (code >= 61 && code <= 67) return "비";
        if (code >= 71 && code <= 77) return "눈";
        if (code >= 80 && code <= 82) return "소나기";
        if (code >= 85 && code <= 86) return "눈보라";
        if (code >= 95) return "뇌우";
        return "-";
    }

    public static void main(String[] a) {
        check(forFeelsLike(30).startsWith("민소매"));
        check(forFeelsLike(28).startsWith("민소매"));
        check(forFeelsLike(27.9).startsWith("반팔"));
        check(forFeelsLike(12).startsWith("자켓"));
        check(forFeelsLike(4.9).startsWith("패딩"));
        check(forFeelsLike(-10).startsWith("패딩"));
        check(advice(15, 3, 0).startsWith("패딩"));          // colder end wins
        check(advice(15, 15, 60).contains("우산 챙기세요"));
        check(advice(15, 15, 35).contains("작은 우산"));
        check(!advice(15, 15, 29).contains("우산"));
        check(weatherName(0).equals("맑음") && weatherName(63).equals("비") && weatherName(73).equals("눈"));
        System.out.println("Outfit OK");
    }

    private static void check(boolean b) { if (!b) throw new AssertionError(); }
}
