package com.erickzgcs.optimizador;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.lang.reflect.Method;
import java.util.concurrent.*;
import java.util.regex.*;
import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {
    private final ExecutorService hilo = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView estado, medidor, consola, tituloConsola;
    private ScrollView scrollConsola;
    private LinearLayout panel;
    private EditText juego, ancho, alto, entrada;
    private SharedPreferences prefs;
    private int termico = -1;
    private final StringBuilder registro = new StringBuilder();

    private final Shizuku.OnRequestPermissionResultListener permiso = (c, r) -> actualizarEstado();
    private final Shizuku.OnBinderReceivedListener conectado = this::actualizarEstado;
    private final Shizuku.OnBinderDeadListener caido = this::actualizarEstado;
    private final Runnable reloj = new Runnable() {
        public void run() { medir(); ui.postDelayed(this, 2000); }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("opt", 0);
        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setBackgroundColor(0xFF10141C);
        raiz.setFitsSystemWindows(true);

        ScrollView sv = new ScrollView(this);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(10), dp(14), dp(20));
        sv.addView(c);
        raiz.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));

        c.addView(texto("OPTIMIZADOR", 26, 0xFF39E58C));
        estado = texto("", 14, Color.WHITE);
        c.addView(estado);
        c.addView(boton("Conectar Shizuku", v -> pedirPermiso()));
        medidor = texto("", 14, 0xFFB8C4D8);
        c.addView(medidor);

        c.addView(seccion("Modo gaming"));
        juego = campo("Paquete del juego (opcional)", InputType.TYPE_CLASS_TEXT);
        juego.setText(prefs.getString("juego", "com.mojang.minecraftpe"));
        c.addView(juego);
        c.addView(boton("Activar modo gaming", v -> gaming()));
        c.addView(boton("Volver a modo normal", v -> normal()));
        c.addView(texto("El modo gaming gasta más batería y calienta más. La protección térmica del teléfono sigue activa.", 12, 0xFF8894A8));

        c.addView(seccion("Limpieza"));
        c.addView(boton("Borrar caché de las apps", v -> correr("pm trim-caches 999G")));
        c.addView(boton("Cerrar apps en segundo plano", v -> correr("am kill-all")));
        c.addView(boton("Ver almacenamiento", v -> { abrirPanel(true); correr("df -h /data"); }));

        c.addView(seccion("Resolución"));
        c.addView(boton("75 %", v -> escalar(75)));
        c.addView(boton("85 %", v -> escalar(85)));
        ancho = campo("Ancho (ej. 1080)", InputType.TYPE_CLASS_NUMBER);
        alto = campo("Alto (ej. 2400)", InputType.TYPE_CLASS_NUMBER);
        c.addView(ancho);
        c.addView(alto);
        c.addView(boton("Aplicar resolución estirada", v -> personalizada()));
        c.addView(boton("Restaurar resolución original", v -> correr("wm size reset; wm density reset")));

        crearPanel(raiz);
        setContentView(raiz);

        Shizuku.addRequestPermissionResultListener(permiso);
        Shizuku.addBinderReceivedListenerSticky(conectado);
        Shizuku.addBinderDeadListener(caido);
        if (Build.VERSION.SDK_INT >= 29)
            getSystemService(PowerManager.class).addThermalStatusListener(s -> termico = s);
        actualizarEstado();
    }

    @Override protected void onResume() { super.onResume(); ui.post(reloj); }
    @Override protected void onPause() { super.onPause(); ui.removeCallbacks(reloj); }
    @Override protected void onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permiso);
        Shizuku.removeBinderReceivedListener(conectado);
        Shizuku.removeBinderDeadListener(caido);
        hilo.shutdown();
        super.onDestroy();
    }

    // ---------- consola deslizante ----------
    private void crearPanel(LinearLayout raiz) {
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(0xFF05070B);
        tituloConsola = texto("▲  CONSOLA (toca o desliza)", 14, 0xFF39E58C);
        tituloConsola.setGravity(Gravity.CENTER);
        tituloConsola.setPadding(0, dp(12), 0, dp(12));
        final float[] y0 = {0};
        tituloConsola.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) y0[0] = e.getRawY();
            if (e.getAction() == MotionEvent.ACTION_UP) {
                float d = e.getRawY() - y0[0];
                if (Math.abs(d) < dp(10)) abrirPanel(scrollConsola.getVisibility() != View.VISIBLE);
                else abrirPanel(d < 0);
            }
            return true;
        });
        panel.addView(tituloConsola);

        scrollConsola = new ScrollView(this);
        consola = texto("", 11, 0xFFB7F5CF);
        consola.setTypeface(Typeface.MONOSPACE);
        consola.setTextIsSelectable(true);
        consola.setPadding(dp(10), 0, dp(10), 0);
        scrollConsola.addView(consola);
        panel.addView(scrollConsola, new LinearLayout.LayoutParams(-1, dp(220)));

        LinearLayout fila = new LinearLayout(this);
        entrada = campo("comando", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        fila.addView(entrada, new LinearLayout.LayoutParams(0, -2, 1));
        fila.addView(boton("▶", v -> {
            String s = entrada.getText().toString().trim();
            if (!s.isEmpty()) correr(s);
        }), new LinearLayout.LayoutParams(dp(60), -2));
        fila.addView(boton("Copiar", v -> {
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("consola", registro));
            aviso("Consola copiada");
        }), new LinearLayout.LayoutParams(dp(90), -2));
        panel.addView(fila);
        raiz.addView(panel);
        abrirPanel(false);
    }

    private void abrirPanel(boolean abrir) {
        int v = abrir ? View.VISIBLE : View.GONE;
        scrollConsola.setVisibility(v);
        ((View) entrada.getParent()).setVisibility(v);
        tituloConsola.setText((abrir ? "▼" : "▲") + "  CONSOLA (toca o desliza)");
    }

    private void anotar(String s) {
        ui.post(() -> {
            registro.append(s).append('\n');
            if (registro.length() > 20000) registro.delete(0, registro.length() - 15000);
            consola.setText(registro);
            scrollConsola.post(() -> scrollConsola.fullScroll(View.FOCUS_DOWN));
        });
    }

    // ---------- Shizuku ----------
    private boolean listo() {
        try {
            return Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Exception e) { return false; }
    }

    private void pedirPermiso() {
        if (!Shizuku.pingBinder()) { aviso("Abre Shizuku e inícialo primero"); return; }
        if (!listo()) Shizuku.requestPermission(1); else aviso("Ya está conectado");
        actualizarEstado();
    }

    private void actualizarEstado() {
        ui.post(() -> estado.setText(listo() ? "● Shizuku conectado" : "○ Shizuku sin conectar"));
    }

    private static class Resultado {
        final int codigo; final String salida;
        Resultado(int c, String s) { codigo = c; salida = s; }
    }

    // se llama solo desde el hilo de fondo
    private Resultado sh(String cmd) {
        try {
            Method m = Shizuku.class.getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
            m.setAccessible(true);
            java.lang.Process p = (java.lang.Process) m.invoke(null,
                    new String[]{"sh", "-c", "exec 2>&1\n" + cmd}, null, null);
            StringBuilder out = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String l;
                while ((l = r.readLine()) != null && out.length() < 8000) out.append(l).append('\n');
            }
            int code = p.waitFor();
            p.destroy();
            anotar("$ " + cmd + "\n" + out + (code == 0 ? "[OK]" : "[ERROR " + code + "]"));
            return new Resultado(code, out.toString());
        } catch (Exception e) {
            anotar("$ " + cmd + "\n[FALLO] " + e);
            return new Resultado(-1, "");
        }
    }

    private boolean exigir() {
        if (listo()) return true;
        aviso("Primero conecta Shizuku");
        return false;
    }

    private void correr(String cmd) {
        if (!exigir()) return;
        hilo.execute(() -> {
            Resultado r = sh(cmd);
            ui.post(() -> aviso(r.codigo == 0 ? "Listo" : "Falló, revisa la consola"));
        });
    }

    // ---------- modos ----------
    private String paquete() {
        String p = juego.getText().toString().trim();
        return p.matches("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+") ? p : "";
    }

    private void gaming() {
        if (!exigir()) return;
        String p = paquete();
        hilo.execute(() -> {
            // guardar los valores originales una sola vez para poder restaurarlos
            if (!prefs.getBoolean("guardado", false)) {
                SharedPreferences.Editor e = prefs.edit().putBoolean("guardado", true);
                for (String[] k : AJUSTES) {
                    Resultado r = sh("settings get " + k[0] + " " + k[1]);
                    e.putString(k[1], r.codigo == 0 ? r.salida.trim() : "null");
                }
                e.apply();
            }
            prefs.edit().putString("juego", p).apply();
            sh("cmd power set-fixed-performance-mode-enabled true");
            for (String[] k : AJUSTES) sh("settings put " + k[0] + " " + k[1] + " " + k[2]);
            if (!p.isEmpty()) sh("cmd game mode performance " + p);
            sh("am kill-all");
            ui.post(() -> aviso("Modo gaming activado"));
        });
    }

    private static final String[][] AJUSTES = {
            {"global", "window_animation_scale", "0.5"},
            {"global", "transition_animation_scale", "0.5"},
            {"global", "animator_duration_scale", "0.5"},
            {"system", "peak_refresh_rate", "120.0"},
            {"system", "min_refresh_rate", "120.0"},
    };

    private void normal() {
        if (!exigir()) return;
        String p = prefs.getString("juego", "");
        hilo.execute(() -> {
            sh("cmd power set-fixed-performance-mode-enabled false");
            if (prefs.getBoolean("guardado", false)) {
                for (String[] k : AJUSTES) {
                    String v = prefs.getString(k[1], "null");
                    if (v.matches("[0-9.]+")) sh("settings put " + k[0] + " " + k[1] + " " + v);
                    else sh("settings delete " + k[0] + " " + k[1]);
                }
                prefs.edit().putBoolean("guardado", false).apply();
            }
            if (!p.isEmpty()) sh("cmd game mode standard " + p);
            ui.post(() -> aviso("Modo normal"));
        });
    }

    // ---------- resolución ----------
    private int[] original() {
        Resultado a = sh("wm size"), d = sh("wm density");
        Matcher m = Pattern.compile("Physical size: (\\d+)x(\\d+)").matcher(a.salida);
        Matcher n = Pattern.compile("Physical density: (\\d+)").matcher(d.salida);
        if (!m.find() || !n.find()) return null;
        return new int[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(n.group(1))};
    }

    private void escalar(int pct) {
        if (!exigir()) return;
        hilo.execute(() -> {
            int[] o = original();
            if (o != null) aplicar(o[0] * pct / 100, o[1] * pct / 100, o[2] * pct / 100);
        });
    }

    private void personalizada() {
        if (!exigir()) return;
        int w, h;
        try {
            w = Integer.parseInt(ancho.getText().toString());
            h = Integer.parseInt(alto.getText().toString());
        } catch (NumberFormatException e) { aviso("Escribe ancho y alto"); return; }
        hilo.execute(() -> {
            int[] o = original();
            if (o == null) return;
            // límites para que la pantalla no quede inservible
            if (w < o[0] / 2 || w > o[0] || h < o[1] / 2 || h > o[1]) {
                ui.post(() -> aviso("Usa de " + o[0] / 2 + "-" + o[0] + " x " + o[1] / 2 + "-" + o[1]));
                return;
            }
            aplicar(w, h, (int) (o[2] * Math.min((float) w / o[0], (float) h / o[1])));
        });
    }

    // Si no confirmas en 15 s se restaura sola, aunque la app se cierre.
    private void aplicar(int w, int h, int dpi) {
        String marca = "/data/local/tmp/optimizador_ok";
        String token = String.valueOf(System.currentTimeMillis());
        Resultado red = sh("echo " + token + " > " + marca + ".pend; (sleep 15; "
                + "[ \"$(cat " + marca + ".pend)\" = " + token + " ] && { wm size reset; wm density reset; }) >/dev/null 2>&1 &");
        if (red.codigo != 0) return;
        if (sh("wm size " + w + "x" + h + " && wm density " + dpi).codigo != 0) return;
        ui.post(() -> {
            if (isFinishing()) return;
            AlertDialog d = new AlertDialog.Builder(this)
                    .setTitle(w + " x " + h)
                    .setMessage("¿Se ve bien? Si no confirmas en 15 segundos vuelve a la original.")
                    .setCancelable(false)
                    .setPositiveButton("Conservar", (x, i) -> correr("echo ok > " + marca + ".pend"))
                    .setNegativeButton("Deshacer", (x, i) -> correr("echo ok > " + marca + ".pend; wm size reset; wm density reset"))
                    .show();
            ui.postDelayed(() -> { if (d.isShowing() && !isDestroyed()) d.dismiss(); }, 14000);
        });
    }

    // ---------- medidor ----------
    private void medir() {
        Intent i = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        float temp = i == null ? 0 : i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
        getSystemService(ActivityManager.class).getMemoryInfo(m);
        StatFs f = new StatFs(Environment.getDataDirectory().getPath());
        String[] niveles = {"normal", "tibio", "moderado", "alto", "crítico", "emergencia", "apagado"};
        String t = termico >= 0 && termico < niveles.length ? niveles[termico] : "?";
        medidor.setText(String.format("Batería: %.1f °C  (térmico: %s)%s\nRAM libre: %.1f de %.1f GB\nEspacio libre: %.1f GB",
                temp, t, temp >= 43 ? "  ⚠ deja que se enfríe" : "",
                m.availMem / 1e9, m.totalMem / 1e9, f.getAvailableBytes() / 1e9));
    }

    // ---------- vista ----------
    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    private void aviso(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
    private TextView texto(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        t.setPadding(0, dp(4), 0, dp(4));
        return t;
    }
    private TextView seccion(String s) {
        TextView t = texto(s, 18, 0xFF39E58C);
        t.setPadding(0, dp(18), 0, dp(6));
        return t;
    }
    private Button boton(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s); b.setAllCaps(false); b.setTextColor(Color.WHITE);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF232B3B); g.setCornerRadius(dp(10));
        b.setBackground(g);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(4), 0, dp(4));
        b.setLayoutParams(p);
        b.setOnClickListener(l);
        return b;
    }
    private EditText campo(String pista, int tipo) {
        EditText e = new EditText(this);
        e.setHint(pista); e.setInputType(tipo); e.setSingleLine(true);
        e.setTextColor(Color.WHITE); e.setHintTextColor(0xFF6B768A);
        return e;
    }
}
