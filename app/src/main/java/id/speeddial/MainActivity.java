package id.speeddial;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.color.DynamicColors;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;

/* Item: {"n": nama, "u": url, "i": ikon} atau {"n": nama, "c": [isi folder]} */
public class MainActivity extends AppCompatActivity {
    private JSONArray root;
    private final ArrayList<JSONObject> path = new ArrayList<>();
    private JSONObject target;
    private MaterialToolbar bar;
    private GridView grid;

    @Override protected void onCreate(Bundle b) {
        DynamicColors.applyToActivityIfAvailable(this);
        super.onCreate(b);
        try { root = new JSONArray(getPreferences(0).getString("data", "[]")); }
        catch (JSONException e) { root = new JSONArray(); }

        bar = new MaterialToolbar(this);
        bar.setBackgroundColor(color(bar, com.google.android.material.R.attr.colorSurfaceContainer));
        bar.setNavigationOnClickListener(v -> onBackPressed());
        Menu m = bar.getMenu();
        m.add(0, 1, 0, "+ Situs").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        m.add(0, 2, 0, "+ Folder").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        m.add(0, 3, 0, "Ekspor");
        m.add(0, 4, 0, "Impor (ganti semua)");
        bar.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == 3) pick(Intent.ACTION_CREATE_DOCUMENT, "application/json", 2);
            else if (id == 4) pick(Intent.ACTION_OPEN_DOCUMENT, "*/*", 3);
            else edit(null, id == 2);
            return true;
        });

        grid = new GridView(this);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(dp(84));
        grid.setVerticalSpacing(dp(20));
        grid.setPadding(dp(8), dp(20), dp(8), dp(20));
        grid.setClipToPadding(false);
        grid.setOnItemClickListener((p, v, i, id) -> open(current().optJSONObject(i)));
        grid.setOnItemLongClickListener((p, v, i, id) -> { actions(i); return true; });
        TextView empty = new TextView(this);
        empty.setText("Masih kosong. Tambahkan situs atau folder dari bar atas.");
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(dp(32), 0, dp(32), 0);
        FrameLayout frame = new FrameLayout(this);
        frame.addView(grid);
        frame.addView(empty);
        grid.setEmptyView(empty);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.addView(bar);
        page.addView(frame, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(page);
        refresh();
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private int color(View v, int attr) { return MaterialColors.getColor(v, attr); }

    private JSONArray current() {
        return path.isEmpty() ? root : path.get(path.size() - 1).optJSONArray("c");
    }

    private void refresh() {
        final JSONArray list = current();
        grid.setAdapter(new BaseAdapter() {
            public int getCount() { return list.length(); }
            public Object getItem(int i) { return list.opt(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View old, ViewGroup parent) { return tile(list.optJSONObject(i)); }
        });
        bar.setTitle(path.isEmpty() ? "Speed Dial" : path.get(path.size() - 1).optString("n"));
        if (path.isEmpty()) bar.setNavigationIcon(null);
        else bar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
    }

    private View tile(JSONObject item) {
        boolean folder = item.has("c");
        String name = item.optString("n");
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);

        FrameLayout icon = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(20));
        bg.setColor(color(grid, folder
            ? com.google.android.material.R.attr.colorTertiaryContainer
            : com.google.android.material.R.attr.colorPrimaryContainer));
        icon.setBackground(bg);

        if (folder || item.has("i")) {
            ImageView image = new ImageView(this);
            if (folder) {
                image.setImageResource(R.drawable.ic_folder);
                image.setColorFilter(color(grid, com.google.android.material.R.attr.colorOnTertiaryContainer));
            } else {
                byte[] data = Base64.decode(item.optString("i"), Base64.DEFAULT);
                image.setImageBitmap(BitmapFactory.decodeByteArray(data, 0, data.length));
            }
            icon.addView(image, new FrameLayout.LayoutParams(dp(36), dp(36), Gravity.CENTER));
        } else {
            TextView letter = new TextView(this);
            letter.setText(name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase());
            letter.setTextSize(24);
            letter.setTextColor(color(grid, com.google.android.material.R.attr.colorOnPrimaryContainer));
            letter.setGravity(Gravity.CENTER);
            icon.addView(letter, new FrameLayout.LayoutParams(-1, -1));
        }
        box.addView(icon, new LinearLayout.LayoutParams(dp(64), dp(64)));

        TextView label = new TextView(this);
        label.setText(name);
        label.setMaxLines(1);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        label.setGravity(Gravity.CENTER);
        label.setTextColor(color(grid, com.google.android.material.R.attr.colorOnSurface));
        label.setPadding(0, dp(6), 0, 0);
        box.addView(label);
        return box;
    }

    private void open(JSONObject item) {
        if (item.has("c")) { path.add(item); refresh(); return; }
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(item.optString("u")))); }
        catch (ActivityNotFoundException e) { toast("Alamat tidak bisa dibuka"); }
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private void save() {
        getPreferences(0).edit().putString("data", root.toString()).apply();
        refresh();
    }

    private void edit(JSONObject old, boolean folder) {
        MaterialAlertDialogBuilder dialog = new MaterialAlertDialogBuilder(this);
        LinearLayout form = new LinearLayout(dialog.getContext());
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(24), dp(8), dp(24), 0);
        EditText name = field(form, "Nama", old == null ? "" : old.optString("n"));
        EditText url = folder ? null : field(form, "Alamat, mis. wikipedia.org", old == null ? "" : old.optString("u"));
        dialog.setTitle(folder ? "Folder" : "Situs")
            .setView(form)
            .setNegativeButton("Batal", null)
            .setPositiveButton("Simpan", (d, w) -> {
                String n = name.getText().toString().trim();
                String u = url == null ? "" : url.getText().toString().trim();
                if (n.isEmpty() || (!folder && u.isEmpty())) {
                    toast("Tidak disimpan: semua kolom harus diisi");
                    return;
                }
                try {
                    JSONObject item = old == null ? new JSONObject() : old;
                    item.put("n", n);
                    if (!folder) {
                        String full = u.contains("://") ? u : "https://" + u;
                        if (!full.equals(item.optString("u"))) item.remove("i");
                        item.put("u", full);
                    } else if (old == null) item.put("c", new JSONArray());
                    if (old == null) current().put(item);
                    save();
                    if (!folder && !item.has("i")) fetchIcon(item);
                } catch (JSONException e) { throw new RuntimeException(e); }
            }).show();
    }

    private EditText field(LinearLayout form, String hint, String value) {
        TextInputLayout layout = new TextInputLayout(form.getContext());
        layout.setHint(hint);
        TextInputEditText e = new TextInputEditText(layout.getContext());
        e.setSingleLine();
        e.setText(value);
        layout.addView(e);
        form.addView(layout);
        return e;
    }

    private void actions(int i) {
        JSONObject item = current().optJSONObject(i);
        List<String> options = new ArrayList<>(Arrays.asList("Ubah", "Pindah ke folder", "Geser ke depan", "Hapus"));
        if (!item.has("c")) options.add("Ikon dari galeri");
        new MaterialAlertDialogBuilder(this).setTitle(item.optString("n"))
            .setItems(options.toArray(new String[0]), (d, which) -> {
                if (which == 0) edit(item, item.has("c"));
                else if (which == 1) move(i, item);
                else if (which == 2 && i > 0) {
                    try {
                        current().put(i, current().opt(i - 1));
                        current().put(i - 1, item);
                    } catch (JSONException e) { throw new RuntimeException(e); }
                    save();
                } else if (which == 3) {
                    new MaterialAlertDialogBuilder(this)
                        .setMessage("Hapus " + item.optString("n") + (item.has("c") ? " beserta isinya?" : "?"))
                        .setNegativeButton("Batal", null)
                        .setPositiveButton("Hapus", (x, y) -> { current().remove(i); save(); })
                        .show();
                } else if (which == 4) {
                    target = item;
                    pick(Intent.ACTION_OPEN_DOCUMENT, "image/*", 1);
                }
            }).show();
    }

    private void folders(JSONArray list, String prefix, JSONObject skip, List<String> names, List<JSONArray> targets) {
        names.add(prefix);
        targets.add(list);
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            if (o != skip && o.has("c"))
                folders(o.optJSONArray("c"), prefix + " / " + o.optString("n"), skip, names, targets);
        }
    }

    private void move(int i, JSONObject item) {
        List<String> names = new ArrayList<>();
        List<JSONArray> targets = new ArrayList<>();
        folders(root, "Beranda", item, names, targets);
        new MaterialAlertDialogBuilder(this).setTitle("Pindah ke")
            .setItems(names.toArray(new String[0]), (d, w) -> {
                if (targets.get(w) == current()) return;
                current().remove(i);
                targets.get(w).put(item);
                save();
            }).show();
    }

    private void pick(String action, String type, int code) {
        Intent in = new Intent(action).addCategory(Intent.CATEGORY_OPENABLE).setType(type);
        if (code == 2) in.putExtra(Intent.EXTRA_TITLE, "speeddial.json");
        startActivityForResult(in, code);
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (result != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        try {
            if (code == 2) {
                try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                    out.write(root.toString().getBytes("UTF-8"));
                }
                toast("Tersimpan");
                return;
            }
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (code == 1 && target != null) setIcon(target, BitmapFactory.decodeStream(in));
                if (code == 3) {
                    root = new JSONArray(new Scanner(in, "UTF-8").useDelimiter("\\A").next());
                    path.clear();
                    save();
                }
            }
        } catch (Exception e) { toast("Gagal membaca atau menulis file"); }
    }

    private void fetchIcon(JSONObject item) {
        Uri u = Uri.parse(item.optString("u"));
        String base = u.getScheme() + "://" + u.getEncodedAuthority();
        new Thread(() -> {
            for (String file : new String[]{"/apple-touch-icon.png", "/favicon.ico"}) {
                try {
                    URLConnection c = new URL(base + file).openConnection();
                    c.setConnectTimeout(5000);
                    c.setReadTimeout(5000);
                    try (InputStream in = c.getInputStream()) {
                        Bitmap b = BitmapFactory.decodeStream(in);
                        if (b != null) { runOnUiThread(() -> setIcon(item, b)); return; }
                    }
                } catch (Exception ignored) { }
            }
        }).start();
    }

    private void setIcon(JSONObject item, Bitmap b) {
        if (b == null) return;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Bitmap.createScaledBitmap(b, 96, 96, true).compress(Bitmap.CompressFormat.PNG, 100, out);
        try { item.put("i", Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)); }
        catch (JSONException e) { return; }
        save();
    }

    @Override public void onBackPressed() {
        if (path.isEmpty()) super.onBackPressed();
        else { path.remove(path.size() - 1); refresh(); }
    }
}
