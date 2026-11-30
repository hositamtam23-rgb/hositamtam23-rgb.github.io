package kr.commute;

/** Turns the on-screen briefing into sentences that sound natural through Korean TTS. */
public final class Speech {
    private Speech() {}

    public static String speakable(String text) {
        StringBuilder out = new StringBuilder("좋은 아침이에요. ");
        for (String line : text.split("\n")) {
            if (line.contains("버튼") || line.contains("키를 넣으면")) continue; // on-screen instructions only
            String s = line
                    .replaceAll("[\\x{1F000}-\\x{1FFFF}\\x{2600}-\\x{27BF}\\x{2B00}-\\x{2BFF}\\x{FE0F}]", "")
                    .replaceAll("\\s*\\(\\d+(\\.\\d+)?km\\)", "")
                    .replace("°C", "도")
                    .replaceAll("(-?\\d+)~(-?\\d+)도", "$1도에서 $2도")
                    .replaceAll("(^|[\\s(])-(\\d)", "$1영하 $2")
                    .replaceAll("비 (\\d+)%", "비 올 확률 $1퍼센트")
                    .replaceAll("(\\d+)%", "$1퍼센트")
                    .replace("확률 0퍼센트", "확률 없음")
                    .replace("평소(", "평소 ")
                    .replace("—", ",").replace("·", ",").replace(":", ",").replace("(", ", ").replace(")", "")
                    .replace("옷차림", "추천 옷차림은")
                    .replaceAll("\\s+", " ").replaceAll(" ,", ",").replaceAll(",+", ",")
                    .replaceAll("^[\\s,]+", "").trim();
            if (s.isEmpty()) continue;
            out.append(s).append(s.endsWith("은") ? " " : ". ");
        }
        return out.append("오늘도 좋은 하루 보내세요.").toString();
    }

    public static void main(String[] a) {
        String t = "🚗 출근길: 지금 출발하면 약 62분 (32.4km)\n"
                + "⚠️ 평소(약 50분)보다 12분 더 걸려요 — 일찍 나서세요\n\n"
                + "🏠 출발 · 수원시 영통구\n맑음 3°C (체감 -1°C) · 오늘 -2~9°C · 비 0%\n\n"
                + "👕 옷차림\n코트, 가죽자켓\n☂️ 비 올 확률 60% — 우산 챙기세요\n"
                + "🚇 출근길: '길찾기' 버튼을 누르면 카카오맵에서 열려요.";
        String s = Speech.speakable(t);
        check(!s.contains("km") && !s.contains("°") && !s.contains("🚗") && !s.contains("버튼"), s);
        check(s.contains("체감 영하 1도"), s);
        check(s.contains("영하 2도에서 9도"), s);
        check(s.contains("비 올 확률 없음"), s);
        check(s.contains("추천 옷차림은 코트"), s);
        check(s.contains("약 62분."), s);
        System.out.println("Speech OK\n" + s);
    }

    private static void check(boolean b, String s) { if (!b) throw new AssertionError(s); }
}
