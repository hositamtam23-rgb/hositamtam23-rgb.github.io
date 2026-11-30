package kr.commute;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Locale;

public class MainActivity extends Activity {
    private TextView result;
    private EditText from, to, time, key, itsKey;
    private CheckBox transit;
    private TextToSpeech tts;
    private boolean ttsReady;
    private String pendingSpeech; // briefing that finished loading before the TTS engine was ready

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (Build.VERSION.SDK_INT >= 33)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);

        SharedPreferences p = Briefing.prefs(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        col.setPadding(pad, pad, pad, pad);

        result = new TextView(this);
        result.setTextSize(17);
        result.setLineSpacing(0, 1.2f);
        col.addView(result);

        LinearLayout row = new LinearLayout(this);
        row.addView(button("새로고침", new View.OnClickListener() { public void onClick(View v) { refresh(); } }));
        col.addView(button("🔊 읽어 주기", new View.OnClickListener() { public void onClick(View v) { speak(result.getText().toString()); } }));
        row.addView(button("길찾기 (카카오맵)", new View.OnClickListener() { public void onClick(View v) { openRoute(); } }));
        col.addView(row);

        col.addView(label("\n⚙️ 설정"));
        from = field(col, "출발지 (예: 수원시 영통구)", p.getString("from", ""));
        to = field(col, "도착지 (예: 서울 강남역)", p.getString("to", ""));
        time = field(col, "알림 시각 (평일, 예: 07:00)",
                String.format(Locale.KOREA, "%02d:%02d", p.getInt("hour", 7), p.getInt("minute", 0)));
        transit = new CheckBox(this);
        transit.setText("대중교통으로 출근");
        transit.setChecked(p.getBoolean("transit", false));
        col.addView(transit);
        key = field(col, "카카오 REST API 키 (예상 시간·지체 시간용)", p.getString("kakaoKey", ""));
        key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        itsKey = field(col, "국가교통정보센터 API 키 (사고·통제 정보용)", p.getString("itsKey", ""));
        itsKey.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        col.addView(button("저장", new View.OnClickListener() { public void onClick(View v) { save(); } }));
        col.addView(button("알람 지금 울려 보기", new View.OnClickListener() { public void onClick(View v) { testAlarm(); } }));

        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        setContentView(sv);
        tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            public void onInit(int status) {
                if (status != TextToSpeech.SUCCESS) return;
                tts.setLanguage(Locale.KOREAN);
                ttsReady = true;
                if (pendingSpeech != null) speak(pendingSpeech);
            }
        });
        // opened by tapping the alarm: read the fresh briefing aloud
        refresh(getIntent().getBooleanExtra("speak", false));
    }

    @Override
    protected void onDestroy() {
        tts.shutdown();
        super.onDestroy();
    }

    private void speak(String briefing) {
        if (!ttsReady) { pendingSpeech = briefing; return; }
        pendingSpeech = null;
        tts.speak(Speech.speakable(briefing), TextToSpeech.QUEUE_FLUSH, null, "briefing");
    }

    private void refresh() { refresh(false); }

    private void refresh(final boolean thenSpeak) {
        result.setText("불러오는 중…");
        new Thread(new Runnable() {
            public void run() {
                final String text = Briefing.build(MainActivity.this);
                runOnUiThread(new Runnable() { public void run() {
                    result.setText(text);
                    if (thenSpeak) speak(text);
                } });
            }
        }).start();
    }

    private void save() {
        final String f = from.getText().toString().trim(), t = to.getText().toString().trim();
        String[] hm = time.getText().toString().trim().split(":");
        final int h, m;
        try {
            h = Integer.parseInt(hm[0].trim());
            m = hm.length > 1 ? Integer.parseInt(hm[1].trim()) : 0;
            if (h < 0 || h > 23 || m < 0 || m > 59) throw new NumberFormatException();
        } catch (Exception e) {
            toast("알림 시각은 07:00 처럼 적어 주세요");
            return;
        }
        if (f.isEmpty() || t.isEmpty()) { toast("출발지와 도착지를 적어 주세요"); return; }
        result.setText("위치 찾는 중…");
        new Thread(new Runnable() {
            public void run() {
                try {
                    double[] a = Briefing.geocode(MainActivity.this, f), b = Briefing.geocode(MainActivity.this, t);
                    Briefing.prefs(MainActivity.this).edit()
                            .putString("from", f).putString("to", t)
                            .putFloat("fromLat", (float) a[0]).putFloat("fromLng", (float) a[1])
                            .putFloat("toLat", (float) b[0]).putFloat("toLng", (float) b[1])
                            .putInt("hour", h).putInt("minute", m)
                            .putBoolean("transit", transit.isChecked())
                            .putString("kakaoKey", key.getText().toString().trim())
                            .putString("itsKey", itsKey.getText().toString().trim())
                            .apply();
                    AlarmReceiver.schedule(getApplicationContext());
                    runOnUiThread(new Runnable() { public void run() {
                        toast(String.format(Locale.KOREA, "저장했어요. 평일 %02d:%02d에 알림이 와요", h, m));
                        refresh();
                    } });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() { public void run() { result.setText("⚠️ " + e.getMessage()); } });
                }
            }
        }).start();
    }

    private void testAlarm() {
        toast("잠시 후 알람이 울려요. 알림을 누르거나 밀면 멈춰요");
        new Thread(new Runnable() {
            public void run() { AlarmReceiver.postBriefing(getApplicationContext(), Briefing.build(MainActivity.this)); }
        }).start();
    }

    private void openRoute() {
        SharedPreferences p = Briefing.prefs(this);
        if (p.getString("from", "").isEmpty()) { toast("먼저 출발지와 도착지를 저장해 주세요"); return; }
        String sp = p.getFloat("fromLat", 0) + "," + p.getFloat("fromLng", 0);
        String ep = p.getFloat("toLat", 0) + "," + p.getFloat("toLng", 0);
        String by = p.getBoolean("transit", false) ? "PUBLICTRANSIT" : "CAR";
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("kakaomap://route?sp=" + sp + "&ep=" + ep + "&by=" + by)));
        } catch (ActivityNotFoundException e) { // no KakaoMap app: open the web version
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://map.kakao.com/link/from/"
                    + Uri.encode(p.getString("from", "")) + "," + sp + "/to/" + Uri.encode(p.getString("to", "")) + "," + ep)));
        }
    }

    private EditText field(LinearLayout col, String hint, String value) {
        col.addView(label(hint));
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setText(value);
        col.addView(e);
        return e;
    }

    private TextView label(String s) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(14);
        return v;
    }

    private Button button(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setOnClickListener(l);
        return b;
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
