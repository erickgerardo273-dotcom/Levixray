package com.erickzgcs.iconos;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.InputStream;
import java.util.*;

public class MainActivity extends Activity {
    private final List<ResolveInfo> todas = new ArrayList<>(), visibles = new ArrayList<>();
    private BaseAdapter adaptador;
    private String paquete, nombre;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) { paquete = b.getString("p"); nombre = b.getString("n"); }
        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setBackgroundColor(0xFF10141C);
        raiz.setFitsSystemWindows(true);
        raiz.setPadding(dp(14), dp(8), dp(14), 0);
        raiz.addView(texto("MIS ICONOS", 24, 0xFF39E58C));
        raiz.addView(texto("Toca una app y elige tu imagen. La app original no se modifica.", 13, 0xFFB8C4D8));
        EditText buscar = new EditText(this);
        buscar.setHint("Buscar app"); buscar.setSingleLine(true);
        buscar.setTextColor(Color.WHITE); buscar.setHintTextColor(0xFF6B768A);
        raiz.addView(buscar);

        PackageManager pm = getPackageManager();
        todas.addAll(pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0));
        Collections.sort(todas, new ResolveInfo.DisplayNameComparator(pm));
        visibles.addAll(todas);

        adaptador = new BaseAdapter() {
            public int getCount() { return visibles.size(); }
            public Object getItem(int i) { return visibles.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View v, ViewGroup g) {
                TextView t = v != null ? (TextView) v : texto("", 16, Color.WHITE);
                ResolveInfo r = visibles.get(i);
                Drawable d = r.loadIcon(getPackageManager());
                d.setBounds(0, 0, dp(44), dp(44));
                t.setText(r.loadLabel(getPackageManager()));
                t.setCompoundDrawables(d, null, null, null);
                t.setCompoundDrawablePadding(dp(14));
                t.setGravity(Gravity.CENTER_VERTICAL);
                t.setPadding(0, dp(8), 0, dp(8));
                return t;
            }
        };
        ListView lista = new ListView(this);
        lista.setAdapter(adaptador);
        lista.setOnItemClickListener((a, v, i, id) -> {
            ResolveInfo r = visibles.get(i);
            paquete = r.activityInfo.packageName;
            nombre = r.loadLabel(getPackageManager()).toString();
            startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), 1);
        });
        raiz.addView(lista, new LinearLayout.LayoutParams(-1, 0, 1));
        buscar.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b2, int c) {}
            public void afterTextChanged(Editable e) {}
            public void onTextChanged(CharSequence s, int a, int b2, int c) {
                String q = s.toString().toLowerCase();
                visibles.clear();
                for (ResolveInfo r : todas)
                    if (r.loadLabel(getPackageManager()).toString().toLowerCase().contains(q)) visibles.add(r);
                adaptador.notifyDataSetChanged();
            }
        });
        setContentView(raiz);
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putString("p", paquete); b.putString("n", nombre);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (res != RESULT_OK || data == null || data.getData() == null || paquete == null) return;
        Bitmap img = leer(data.getData());
        if (img == null) { aviso("No pude abrir esa imagen"); return; }
        vistaPrevia(img);
    }

    // lee la imagen reducida para que una foto enorme no agote la memoria
    private Bitmap leer(Uri uri) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(in, null, o); }
            o.inSampleSize = 1;
            while (Math.min(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= 432) o.inSampleSize *= 2;
            o.inJustDecodeBounds = false;
            try (InputStream in = getContentResolver().openInputStream(uri)) { return BitmapFactory.decodeStream(in, null, o); }
        } catch (Exception e) { return null; }
    }

    // Lienzo de icono adaptable: 432 px, de los que el launcher muestra los 288 del centro.
    private Bitmap ajustar(Bitmap img, int lado) {
        Bitmap salida = Bitmap.createBitmap(432, 432, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(salida);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        c.drawColor(img.getPixel(0, 0) | 0xFF000000);
        int m = Math.min(img.getWidth(), img.getHeight());
        Rect corte = new Rect((img.getWidth() - m) / 2, (img.getHeight() - m) / 2,
                (img.getWidth() + m) / 2, (img.getHeight() + m) / 2);
        int borde = (432 - lado) / 2;
        c.drawBitmap(img, corte, new Rect(borde, borde, borde + lado, borde + lado), p);
        return salida;
    }

    private void vistaPrevia(Bitmap img) {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        v.setPadding(dp(20), dp(10), dp(20), 0);
        ImageView vista = new ImageView(this);
        v.addView(vista, new LinearLayout.LayoutParams(dp(150), dp(150)));
        v.addView(texto("Tamaño de la imagen", 13, Color.LTGRAY));
        SeekBar barra = new SeekBar(this);
        barra.setMax(232);                      // de 200 a 432 px
        final Bitmap[] listo = new Bitmap[1];
        barra.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int n, boolean u) {
                listo[0] = ajustar(img, 200 + n);
                // muestra solo la parte que se verá en el inicio
                vista.setImageBitmap(Bitmap.createBitmap(listo[0], 72, 72, 288, 288));
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        barra.setProgress(88);
        v.addView(barra, new LinearLayout.LayoutParams(-1, -2));
        EditText titulo = new EditText(this);
        titulo.setSingleLine(true); titulo.setText(nombre);
        v.addView(titulo, new LinearLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(this).setTitle("Nuevo icono").setView(v)
                .setPositiveButton("Crear", (d, w) -> crear(listo[0], titulo.getText().toString().trim()))
                .setNegativeButton("Cancelar", null).show();
    }

    private void crear(Bitmap icono, String titulo) {
        ShortcutManager sm = getSystemService(ShortcutManager.class);
        Intent abrir = getPackageManager().getLaunchIntentForPackage(paquete);
        if (abrir == null || !sm.isRequestPinShortcutSupported()) { aviso("Tu launcher no lo permite"); return; }
        ShortcutInfo s = new ShortcutInfo.Builder(this, paquete + "-" + System.currentTimeMillis())
                .setShortLabel(titulo.isEmpty() ? nombre : titulo)
                .setIcon(Icon.createWithAdaptiveBitmap(icono))
                .setIntent(abrir)
                .build();
        sm.requestPinShortcut(s, null);
        aviso("Si no aparece, permite \"Accesos directos en la pantalla de inicio\" para Mis Iconos");
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    private void aviso(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
    private TextView texto(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        return t;
    }
}
