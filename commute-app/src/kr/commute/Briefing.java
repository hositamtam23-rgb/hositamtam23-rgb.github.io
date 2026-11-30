package kr.commute;

import android.content.Context;
import android.content.SharedPreferences;
import android.location.Address;
import android.location.Geocoder;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.Locale;
import org.json.JSONObject;

/** Builds the morning briefing text. Blocking: call off the main thread. */
public final class Briefing {
    private Briefing() {}

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("commute", Context.MODE_PRIVATE);
    }

    /** Returns {lat, lng} for a place name, or throws with a readable message. */
    public static double[] geocode(Context c, String place) throws Exception {
        if (!Geocoder.isPresent()) throw new Exception("이 휴대폰은 주소 검색을 지원하지 않아요");
        List<Address> r = new Geocoder(c, Locale.KOREA).getFromLocationName(place, 1);
        if (r == null || r.isEmpty()) throw new Exception("'" + place + "' 위치를 찾지 못했어요. 더 자세히 적어 주세요 (예: 수원시 영통구)");
        return new double[]{r.get(0).getLatitude(), r.get(0).getLongitude()};
    }

    public static String build(Context c) {
        SharedPreferences p = prefs(c);
        String from = p.getString("from", ""), to = p.getString("to", "");
        if (from.isEmpty() || to.isEmpty()) return "아래에서 출발지와 도착지를 저장해 주세요.";
        double fLat = p.getFloat("fromLat", 0), fLng = p.getFloat("fromLng", 0);
        double tLat = p.getFloat("toLat", 0), tLng = p.getFloat("toLng", 0);

        StringBuilder sb = new StringBuilder();
        try {
            JSONObject a = weather(fLat, fLng), b = weather(tLat, tLng);
            sb.append("🏠 출발 · ").append(from).append('\n').append(line(a)).append("\n\n");
            sb.append("🏢 도착 · ").append(to).append('\n').append(line(b)).append("\n\n");
            sb.append("👕 옷차림\n").append(Outfit.advice(feels(a), feels(b), Math.max(rain(a), rain(b))));
        } catch (Exception e) {
            sb.append("⚠️ 날씨를 불러오지 못했어요 (").append(e.getMessage()).append(")");
        }
        sb.append("\n\n").append(traffic(p, fLat, fLng, tLat, tLng));
        return sb.toString();
    }

    private static JSONObject weather(double lat, double lng) throws Exception {
        return new JSONObject(get("https://api.open-meteo.com/v1/forecast?latitude=" + lat + "&longitude=" + lng
                + "&current=temperature_2m,apparent_temperature,weather_code"
                + "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max"
                + "&timezone=Asia%2FSeoul&forecast_days=1", null));
    }

    private static double feels(JSONObject w) throws Exception {
        return w.getJSONObject("current").getDouble("apparent_temperature");
    }

    private static int rain(JSONObject w) throws Exception {
        return w.getJSONObject("daily").getJSONArray("precipitation_probability_max").optInt(0, 0);
    }

    private static String line(JSONObject w) throws Exception {
        JSONObject cur = w.getJSONObject("current"), d = w.getJSONObject("daily");
        return String.format(Locale.KOREA, "%s %.0f°C (체감 %.0f°C) · 오늘 %.0f~%.0f°C · 비 %d%%",
                Outfit.weatherName(cur.getInt("weather_code")), cur.getDouble("temperature_2m"),
                cur.getDouble("apparent_temperature"), d.getJSONArray("temperature_2m_min").getDouble(0),
                d.getJSONArray("temperature_2m_max").getDouble(0), rain(w));
    }

    private static String traffic(SharedPreferences p, double fLat, double fLng, double tLat, double tLng) {
        if (p.getBoolean("transit", false)) return "🚇 출근길: '길찾기' 버튼을 누르면 카카오맵에서 실시간 대중교통 경로가 열려요.";
        String key = p.getString("kakaoKey", "").trim();
        if (key.isEmpty()) return "🚗 출근길: '길찾기' 버튼을 누르면 카카오맵에서 실시간 교통이 열려요.\n(카카오 키를 넣으면 예상 시간이 여기에 바로 보여요)";
        try {
            JSONObject r = new JSONObject(get("https://apis-navi.kakaomobility.com/v1/directions?origin="
                    + fLng + "," + fLat + "&destination=" + tLng + "," + tLat, "KakaoAK " + key))
                    .getJSONArray("routes").getJSONObject(0);
            if (r.getInt("result_code") != 0) return "🚗 출근길: 경로를 찾지 못했어요 (" + r.optString("result_msg") + ")";
            JSONObject s = r.getJSONObject("summary");
            return String.format(Locale.KOREA, "🚗 출근길: 지금 출발하면 약 %d분 (%.1fkm)",
                    Math.round(s.getInt("duration") / 60.0), s.getInt("distance") / 1000.0);
        } catch (Exception e) {
            return "🚗 출근길: 교통 정보를 불러오지 못했어요 (" + e.getMessage() + ")";
        }
    }

    private static String get(String url, String auth) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(10000);
        if (auth != null) c.setRequestProperty("Authorization", auth);
        try {
            int code = c.getResponseCode();
            InputStream in = code < 400 ? c.getInputStream() : c.getErrorStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; in != null && (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            if (code >= 400) throw new Exception("HTTP " + code + (code == 401 ? " — 카카오 키를 확인해 주세요" : ""));
            return out.toString("UTF-8");
        } finally {
            c.disconnect();
        }
    }
}
