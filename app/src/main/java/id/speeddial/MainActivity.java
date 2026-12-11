package id.speeddial;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.view.*;
import android.widget.*;
import androidx.appcompat.widget.SearchView;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.navigation.NavigationBarView;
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

    private final ArrayList<JSONObject> shown = new ArrayList<>();
    private final Set<JSONObject> selected = new HashSet<>();
    private boolean selecting;
    private String query = "";
    private int tab = 10;
    private TextView empty;
    private LinearLayout panel;
    private FloatingActionButton fab;

    @Override protected void onCreate(Bundle b) {
        DynamicColors.applyToActivityIfAvailable(this);
        super.onCreate(b);
        try { root = new JSONArray(getPreferences(0).getString("data", "[]")); }
        catch (JSONException e) { root = new JSONArray(); }

        bar = new MaterialToolbar(this);
        bar.setNavigationOnClickListener(v -> onBackPressed());
        Menu m = bar.getMenu();
        SearchView search = new SearchView(this);
        search.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            public boolean onQueryTextSubmit(String q) { return true; }
            public boolean onQueryTextChange(String q) { query = q.toLowerCase(); refresh(); return true; }
        });
        MenuItem find = m.add(0, 1, 0, "Cari").setIcon(R.drawable.ic_search).setActionView(search);
        find.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS | MenuItem.SHOW_AS_ACTION_COLLAPSE_ACTION_VIEW);
        m.add(0, 2, 0, "Pilih").setIcon(R.drawable.ic_select).setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        m.add(0, 3, 0, "Pindahkan terpilih");
        m.add(0, 4, 0, "Hapus terpilih");
        m.add(0, 5, 0, "Urutkan A-Z");
        bar.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == 2) { selecting = !selecting; selected.clear(); refresh(); }
            else if (id == 3) move(new ArrayList<>(selected));
            else if (id == 4) delete(new ArrayList<>(selected));
            else if (id == 5) sort();
            return id != 1;
        });

        grid = new GridView(this);
        grid.setNumColumns(5);
        grid.setVerticalSpacing(dp(24));
        grid.setPadding(dp(4), dp(12), dp(4), dp(96));
        grid.setClipToPadding(false);
        grid.setOnItemClickListener((p, v, i, id) -> {
            JSONObject o = shown.get(i);
            if (!selecting) open(o);
            else { if (!selected.remove(o)) selected.add(o); refresh(); }
        });
        grid.setOnItemLongClickListener((p, v, i, id) -> { actions(shown.get(i)); return true; });
        empty = new TextView(this);
        empty.setGravity(Gravity.CENTER);
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(24), dp(16), dp(24), 0);
        fab = new FloatingActionButton(this);
        fab.setImageResource(R.drawable.ic_add);
        fab.setContentDescription("Tambah");
        fab.setOnClickListener(v -> new MaterialAlertDialogBuilder(this)
            .setItems(new String[]{"Situs", "Folder"}, (d, w) -> edit(null, w == 1)).show());
        FrameLayout frame = new FrameLayout(this);
        frame.addView(grid);
        frame.addView(empty);
        frame.addView(panel);
        FrameLayout.LayoutParams corner = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        corner.setMargins(dp(16), dp(16), dp(16), dp(16));
        frame.addView(fab, corner);

        BottomNavigationView nav = new BottomNavigationView(this);
        nav.setLabelVisibilityMode(NavigationBarView.LABEL_VISIBILITY_LABELED);
        String[] titles = {"Home", "Sites", "Settings", "About"};
        int[] icons = {R.drawable.ic_home, R.drawable.ic_apps, R.drawable.ic_settings, R.drawable.ic_info};
        for (int i = 0; i < 4; i++) nav.getMenu().add(0, 10 + i, i, titles[i]).setIcon(icons[i]);
        nav.setOnItemSelectedListener(item -> {
            tab = item.getItemId();
            path.clear(); selected.clear(); selecting = false;
            find.collapseActionView();
            refresh();
            return true;
        });

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.addView(bar);
        page.addView(frame, new LinearLayout.LayoutParams(-1, 0, 1));
        page.addView(nav);
        setContentView(page);
        refresh();
    }

    private void button(String text, Runnable action) {
        MaterialButton b = new MaterialButton(this);
        b.setText(text);
        b.setOnClickListener(v -> action.run());
        panel.addView(b, new LinearLayout.LayoutParams(-1, -2));
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private int color(View v, int attr) { return MaterialColors.getColor(v, attr); }

    private JSONArray current() {
        return path.isEmpty() ? root : path.get(path.size() - 1).optJSONArray("c");
    }

    private void collect(JSONArray list, List<JSONObject> out) {
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            if (o.has("c")) collect(o.optJSONArray("c"), out);
            else out.add(o);
        }
    }

    private void refresh() {
        boolean list = tab < 12;
        shown.clear();
        if (tab == 11 || !query.isEmpty()) collect(root, shown);
        else for (int i = 0; i < current().length(); i++) shown.add(current().optJSONObject(i));
        if (!query.isEmpty()) shown.removeIf(o -> !(o.optString("n") + " " + o.optString("u")).toLowerCase().contains(query));
        grid.setVisibility(list ? View.VISIBLE : View.GONE);
        fab.setVisibility(list ? View.VISIBLE : View.GONE);
        panel.setVisibility(list ? View.GONE : View.VISIBLE);
        empty.setVisibility(list && shown.isEmpty() ? View.VISIBLE : View.GONE);
        empty.setText(query.isEmpty() ? "Ketuk + untuk menambah" : "Tidak ditemukan");
        panel.removeAllViews();
        if (tab == 12) {
            button("Ekspor daftar", () -> pick(Intent.ACTION_CREATE_DOCUMENT, "application/json", 2));
            button("Impor (ganti semua)", () -> pick(Intent.ACTION_OPEN_DOCUMENT, "*/*", 3));
        } else if (tab == 13) {
            TextView about = new TextView(this);
            about.setText("Speed Dial 3.0\\nPintasan situs dengan folder.");
            panel.addView(about);
        }
        grid.setAdapter(new BaseAdapter() {
            public int getCount() { return shown.size(); }
            public Object getItem(int i) { return shown.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View old, ViewGroup parent) { return tile(shown.get(i)); }
        });
        for (int id = 1; id <= 5; id++)
            bar.getMenu().findItem(id).setVisible(list && (id != 3 && id != 4 || selecting));
        bar.setTitle(selecting ? selected.size() + " dipilih"
            : !path.isEmpty() ? path.get(path.size() - 1).optString("n")
            : new String[]{"Speed Dial", "Sites", "Settings", "About"}[tab - 10]);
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
        bg.setCornerRadius(dp(10));
        bg.setColor(color(grid, folder
            ? com.google.android.material.R.attr.colorTertiaryContainer
            : com.google.android.material.R.attr.colorPrimaryContainer));
        icon.setBackground(bg);
        icon.setClipToOutline(true);
        box.setAlpha(selected.contains(item) ? 0.35f : 1f);

        if (folder || item.has("i")) {
            ImageView image = new ImageView(this);
            if (folder) {
                image.setImageResource(R.drawable.ic_folder);
                image.setColorFilter(color(grid, com.google.android.material.R.attr.colorOnTertiaryContainer));
            } else {
                byte[] data = Base64.decode(item.optString("i"), Base64.DEFAULT);
                image.setImageBitmap(BitmapFactory.decodeByteArray(data, 0, data.length));
            }
            icon.addView(image, new FrameLayout.LayoutParams(dp(folder ? 24 : 40), dp(folder ? 24 : 40), Gravity.CENTER));
        } else {
            TextView letter = new TextView(this);
            letter.setText(name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase());
            letter.setTextSize(18);
            letter.setTextColor(color(grid, com.google.android.material.R.attr.colorOnPrimaryContainer));
            letter.setGravity(Gravity.CENTER);
            icon.addView(letter, new FrameLayout.LayoutParams(-1, -1));
        }
        box.addView(icon, new LinearLayout.LayoutParams(dp(40), dp(40)));

        TextView label = new TextView(this);
        label.setText(name);
        label.setMaxLines(1);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        label.setGravity(Gravity.CENTER);
        label.setTextColor(color(grid, com.google.android.material.R.attr.colorOnSurfaceVariant));
        label.setTextSize(12);
        label.setPadding(dp(2), dp(12), dp(2), 0);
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

    private JSONArray parentOf(JSONArray list, JSONObject item) {
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            if (o == item) return list;
            JSONArray found = o.has("c") ? parentOf(o.optJSONArray("c"), item) : null;
            if (found != null) return found;
        }
        return null;
    }

    private int indexOf(JSONArray list, JSONObject item) {
        for (int i = 0; i < list.length(); i++) if (list.opt(i) == item) return i;
        return -1;
    }

    private void actions(JSONObject item) {
        List<String> options = new ArrayList<>(Arrays.asList("Ubah", "Pindah ke folder", "Geser ke depan", "Hapus"));
        if (!item.has("c")) options.add("Ikon dari galeri");
        new MaterialAlertDialogBuilder(this).setTitle(item.optString("n"))
            .setItems(options.toArray(new String[0]), (d, which) -> {
                if (which == 0) edit(item, item.has("c"));
                else if (which == 1) move(Collections.singletonList(item));
                else if (which == 2) {
                    JSONArray list = parentOf(root, item);
                    int i = indexOf(list, item);
                    if (i == 0) return;
                    try { list.put(i, list.opt(i - 1)); list.put(i - 1, item); }
                    catch (JSONException e) { throw new RuntimeException(e); }
                    save();
                } else if (which == 3) delete(Collections.singletonList(item));
                else { target = item; pick(Intent.ACTION_OPEN_DOCUMENT, "image/*", 1); }
            }).show();
    }

    private void remove(JSONObject item) {
        JSONArray list = parentOf(root, item);
        if (list != null) list.remove(indexOf(list, item));
    }

    private void delete(List<JSONObject> items) {
        if (items.isEmpty()) return;
        new MaterialAlertDialogBuilder(this)
            .setMessage("Hapus " + items.size() + " item? Isi folder ikut terhapus.")
            .setNegativeButton("Batal", null)
            .setPositiveButton("Hapus", (d, w) -> {
                for (JSONObject o : items) remove(o);
                selected.clear(); selecting = false;
                save();
            }).show();
    }

    private void sort() {
        JSONArray list = current();
        List<JSONObject> items = new ArrayList<>();
        for (int i = 0; i < list.length(); i++) items.add(list.optJSONObject(i));
        items.sort((a, b) -> a.optString("n").compareToIgnoreCase(b.optString("n")));
        try { for (int i = 0; i < items.size(); i++) list.put(i, items.get(i)); }
        catch (JSONException e) { throw new RuntimeException(e); }
        save();
    }

    private void folders(JSONArray list, String prefix, List<JSONObject> skip, List<String> names, List<JSONArray> targets) {
        names.add(prefix);
        targets.add(list);
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            if (!skip.contains(o) && o.has("c"))
                folders(o.optJSONArray("c"), prefix + " / " + o.optString("n"), skip, names, targets);
        }
    }

    private void move(List<JSONObject> items) {
        if (items.isEmpty()) return;
        List<String> names = new ArrayList<>();
        List<JSONArray> targets = new ArrayList<>();
        folders(root, "Beranda", items, names, targets);
        new MaterialAlertDialogBuilder(this).setTitle("Pindah ke")
            .setItems(names.toArray(new String[0]), (d, w) -> {
                for (JSONObject o : items) { remove(o); targets.get(w).put(o); }
                selected.clear(); selecting = false;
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
