package id.speeddial;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.util.Base64;
import java.io.*;
import java.net.*;

/* Item: {"n": nama, "u": url} atau {"n": nama, "c": [isi folder]} */
public class MainActivity extends Activity {
    private JSONArray root;
    private final ArrayList<JSONObject> path = new ArrayList<>();
    private GridView grid;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        try { root = new JSONArray(getPreferences(0).getString("data", "[]")); }
        catch (JSONException e) { root = new JSONArray(); }
        grid = new GridView(this);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(dp(84));
        grid.setVerticalSpacing(dp(16));
        grid.setPadding(dp(8), dp(16), dp(8), dp(16));
        grid.setOnItemClickListener((p, v, i, id) -> open(current().optJSONObject(i)));
        grid.setOnItemLongClickListener((p, v, i, id) -> { actions(i); return true; });
        TextView empty = new TextView(this);
        empty.setText("Masih kosong. Ketuk + Situs atau + Folder di atas.");
        empty.setGravity(Gravity.CENTER);
        FrameLayout frame = new FrameLayout(this);
        frame.addView(grid);
        frame.addView(empty);
        grid.setEmptyView(empty);
        setContentView(frame);
        refresh();
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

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
        setTitle(path.isEmpty() ? "Speed Dial" : path.get(path.size() - 1).optString("n"));
        getActionBar().setDisplayHomeAsUpEnabled(!path.isEmpty());
    }

    private View tile(JSONObject item) {
        String name = item.optString("n");
        boolean folder = item.has("c");
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView icon = new TextView(this);
        icon.setText(folder ? "📁" : name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase());
        icon.setTextSize(24);
        icon.setTextColor(Color.WHITE);
        icon.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(16));
        float hue = (name.hashCode() & 0x7fffffff) % 360;
        bg.setColor(folder ? Color.GRAY : Color.HSVToColor(new float[]{hue, 0.65f, 0.65f}));
        icon.setBackground(bg);
        box.addView(icon, new LinearLayout.LayoutParams(dp(60), dp(60)));
        TextView label = new TextView(this);
        label.setText(name);
        label.setMaxLines(1);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        label.setGravity(Gravity.CENTER);
        box.addView(label);
        return box;
    }

    private void open(JSONObject item) {
        if (item.has("c")) { path.add(item); refresh(); return; }
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(item.optString("u")))); }
        catch (ActivityNotFoundException e) { Toast.makeText(this, "Alamat tidak bisa dibuka", Toast.LENGTH_SHORT).show(); }
    }

    private void save() {
        getPreferences(0).edit().putString("data", root.toString()).apply();
        refresh();
    }

    private void edit(JSONObject old, boolean folder) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), 0, dp(20), 0);
        EditText name = field(form, "Nama", old == null ? "" : old.optString("n"));
        EditText url = folder ? null : field(form, "Alamat, mis. wikipedia.org", old == null ? "" : old.optString("u"));
        new AlertDialog.Builder(this)
            .setTitle(folder ? "Folder" : "Situs")
            .setView(form)
            .setNegativeButton("Batal", null)
            .setPositiveButton("Simpan", (d, w) -> {
                String n = name.getText().toString().trim();
                String u = url == null ? "" : url.getText().toString().trim();
                if (n.isEmpty() || (!folder && u.isEmpty())) {
                    Toast.makeText(this, "Tidak disimpan: semua kolom harus diisi", Toast.LENGTH_SHORT).show();
                    return;
                }
                try {
                    JSONObject item = old == null ? new JSONObject() : old;
                    item.put("n", n);
                    if (!folder) item.put("u", u.contains("://") ? u : "https://" + u);
                    else if (old == null) item.put("c", new JSONArray());
                    if (old == null) current().put(item);
                    save();
                } catch (JSONException e) { throw new RuntimeException(e); }
            }).show();
    }

    private EditText field(LinearLayout form, String hint, String value) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setSingleLine();
        e.setText(value);
        form.addView(e);
        return e;
    }

    private void actions(int i) {
        JSONObject item = current().optJSONObject(i);
        String[] options = {"Ubah", "Pindah ke folder", "Geser ke depan", "Hapus"};
        new AlertDialog.Builder(this).setTitle(item.optString("n")).setItems(options, (d, which) -> {
            if (which == 0) edit(item, item.has("c"));
            else if (which == 1) move(i, item);
            else if (which == 2 && i > 0) {
                try {
                    current().put(i, current().opt(i - 1));
                    current().put(i - 1, item);
                } catch (JSONException e) { throw new RuntimeException(e); }
                save();
            } else if (which == 3) {
                new AlertDialog.Builder(this)
                    .setMessage("Hapus " + item.optString("n") + (item.has("c") ? " beserta isinya?" : "?"))
                    .setNegativeButton("Batal", null)
                    .setPositiveButton("Hapus", (x, y) -> { current().remove(i); save(); })
                    .show();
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
        new AlertDialog.Builder(this).setTitle("Pindah ke")
            .setItems(names.toArray(new String[0]), (d, w) -> {
                if (targets.get(w) == current()) return;
                current().remove(i);
                targets.get(w).put(item);
                save();
            }).show();
    }

    @Override public boolean onCreateOptionsMenu(Menu m) {
        m.add(0, 1, 0, "+ Situs").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        m.add(0, 2, 0, "+ Folder").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        return true;
    }

    @Override public boolean onOptionsItemSelected(MenuItem m) {
        if (m.getItemId() == android.R.id.home) onBackPressed();
        else edit(null, m.getItemId() == 2);
        return true;
    }

    @Override public void onBackPressed() {
        if (path.isEmpty()) super.onBackPressed();
        else { path.remove(path.size() - 1); refresh(); }
    }
}
