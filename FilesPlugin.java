package com.wntgamecheet.app;

import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.webkit.MimeTypeMap;
import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.FileProvider;
import com.getcapacitor.*;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.*;
import java.util.*;
import java.util.zip.*;

@CapacitorPlugin(name = "Files")
public class FilesPlugin extends Plugin {
    private File root() { return Environment.getExternalStorageDirectory(); }
    private File trash() { return new File(root(), ".WNTTrash"); }
    private SharedPreferences bin() { return getContext().getSharedPreferences("wnt_trash", 0); }
    private boolean granted(String p) { return ActivityCompat.checkSelfPermission(getContext(), p) == PackageManager.PERMISSION_GRANTED; }

    @PluginMethod
    public void status(final PluginCall call) {
        new Thread(() -> {
            try { readStatus(call); }
            catch (Throwable e) { call.reject(String.valueOf(e)); }
        }).start();
    }

    private void readStatus(PluginCall call) {
        Context c = getContext();
        JSObject o = new JSObject();
        o.put("storage", Build.VERSION.SDK_INT >= 30 ? Environment.isExternalStorageManager() : granted(Manifest.permission.WRITE_EXTERNAL_STORAGE));
        o.put("notify", NotificationManagerCompat.from(c).areNotificationsEnabled());
        o.put("install", Build.VERSION.SDK_INT < 26 || c.getPackageManager().canRequestPackageInstalls());
        o.put("battery", Build.VERSION.SDK_INT < 23 || ((PowerManager) c.getSystemService(Context.POWER_SERVICE)).isIgnoringBatteryOptimizations(c.getPackageName()));
        o.put("root", root().getPath());
        o.put("total", root().getTotalSpace());
        o.put("free", root().getUsableSpace());
        for (File f : c.getExternalFilesDirs(null)) {
            if (f != null && Environment.isExternalStorageRemovable(f)) o.put("sd", f.getPath().split("/Android/")[0]);
        }
        call.resolve(o);
    }

    @PluginMethod
    public void request(PluginCall call) {
        String n = call.getString("name", "");
        Uri pkg = Uri.parse("package:" + getContext().getPackageName());
        try {
            if (n.equals("storage") && Build.VERSION.SDK_INT >= 30) go(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, pkg));
            else if (n.equals("storage")) ActivityCompat.requestPermissions(getActivity(), new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
            else if (n.equals("notify") && Build.VERSION.SDK_INT >= 33 && !granted("android.permission.POST_NOTIFICATIONS")) ActivityCompat.requestPermissions(getActivity(), new String[]{"android.permission.POST_NOTIFICATIONS"}, 2);
            else if (n.equals("install") && Build.VERSION.SDK_INT >= 26) go(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, pkg));
            else if (n.equals("apps")) go(new Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS));
            else if (n.equals("battery")) go(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            else go(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg));
        } catch (Exception e) {
            go(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg));
        }
        call.resolve();
    }
    private void go(Intent i) { getActivity().startActivity(i); }

    private JSObject info(File f) {
        JSObject o = new JSObject();
        o.put("name", f.getName());
        o.put("path", f.getPath());
        o.put("dir", f.isDirectory());
        o.put("size", f.length());
        o.put("time", f.lastModified());
        if (f.isDirectory()) { String[] c = f.list(); o.put("count", c == null ? 0 : c.length); }
        return o;
    }

    private final java.util.concurrent.ExecutorService thumbs = java.util.concurrent.Executors.newFixedThreadPool(3);

    private List<Object[]> index() {
        List<Object[]> out = new ArrayList<>();
        String[] cols = {"_data", "_size", "date_modified"};
        try (android.database.Cursor c = getContext().getContentResolver().query(android.provider.MediaStore.Files.getContentUri("external"), cols, null, null, null)) {
            while (c != null && c.moveToNext()) {
                String p = c.getString(0);
                if (p != null && !p.contains("/.")) out.add(new Object[]{p, c.getLong(1), c.getLong(2)});
            }
        }
        return out;
    }

    private long sizeOf(File f) {
        if (!f.isDirectory()) return f.length();
        long n = 0;
        File[] l = f.listFiles();
        if (l != null) for (File c : l) n += sizeOf(c);
        return n;
    }

    private String md5(File f) throws Exception {
        java.security.MessageDigest d = java.security.MessageDigest.getInstance("MD5");
        try (InputStream in = new FileInputStream(f)) {
            byte[] b = new byte[65536];
            for (int n; (n = in.read(b)) > 0; ) d.update(b, 0, n);
        }
        return Arrays.toString(d.digest());
    }

    private JSObject thumb(File f) throws Exception {
        File t = new File(getContext().getCacheDir(), "th" + (f.getPath() + f.lastModified()).hashCode() + ".jpg");
        if (!t.exists()) {
            android.graphics.Bitmap m;
            String low = f.getName().toLowerCase();
            if (low.endsWith(".apk")) {
                android.content.pm.PackageManager pm = getContext().getPackageManager();
                android.content.pm.PackageInfo p = pm.getPackageArchiveInfo(f.getPath(), 0);
                p.applicationInfo.sourceDir = p.applicationInfo.publicSourceDir = f.getPath();
                android.graphics.drawable.Drawable d = p.applicationInfo.loadIcon(pm);
                m = android.graphics.Bitmap.createBitmap(192, 192, android.graphics.Bitmap.Config.ARGB_8888);
                d.setBounds(0, 0, 192, 192);
                d.draw(new android.graphics.Canvas(m));
            } else if (low.endsWith(".pdf")) {
                try (ParcelFileDescriptor fd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
                     android.graphics.pdf.PdfRenderer pdf = new android.graphics.pdf.PdfRenderer(fd);
                     android.graphics.pdf.PdfRenderer.Page page = pdf.openPage(0)) {
                    m = android.graphics.Bitmap.createBitmap(192, 256, android.graphics.Bitmap.Config.ARGB_8888);
                    m.eraseColor(-1);
                    page.render(m, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                }
            } else if (type(f.getName()).equals("audio")) {
                android.media.MediaMetadataRetriever mr = new android.media.MediaMetadataRetriever();
                try {
                    mr.setDataSource(f.getPath());
                    byte[] art = mr.getEmbeddedPicture();
                    m = art == null ? null : android.graphics.BitmapFactory.decodeByteArray(art, 0, art.length);
                } finally { mr.release(); }
            } else if (type(f.getName()).equals("video")) m = android.media.ThumbnailUtils.createVideoThumbnail(f.getPath(), 1);
            else if (Build.VERSION.SDK_INT >= 29) m = android.media.ThumbnailUtils.createImageThumbnail(f, new android.util.Size(256, 256), null);
            else {
                android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
                o.inSampleSize = 8;
                m = android.graphics.BitmapFactory.decodeFile(f.getPath(), o);
            }
            if (m == null) throw new IOException("No preview");
            try (OutputStream out = new FileOutputStream(t)) { m.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, out); }
        }
        JSObject r = new JSObject();
        r.put("thumb", t.getPath());
        return r;
    }

    private String type(String n) {
        String e = n.substring(n.lastIndexOf('.') + 1).toLowerCase();
        if (Arrays.asList("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic").contains(e)) return "image";
        if (Arrays.asList("mp4", "mkv", "3gp", "webm", "mov", "avi").contains(e)) return "video";
        if (Arrays.asList("mp3", "m4a", "wav", "ogg", "flac", "aac", "opus", "amr").contains(e)) return "audio";
        if (Arrays.asList("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "html").contains(e)) return "doc";
        if (Arrays.asList("zip", "rar", "7z", "tar", "gz").contains(e)) return "zip";
        return e.equals("apk") ? "apk" : "";
    }

    private File free(File f) {
        String n = f.getName();
        int dot = f.isDirectory() ? -1 : n.lastIndexOf('.');
        String a = dot > 0 ? n.substring(0, dot) : n, b = dot > 0 ? n.substring(dot) : "";
        for (int i = 1; f.exists(); i++) f = new File(f.getParentFile(), a + " (" + i + ")" + b);
        return f;
    }

    private void pipe(InputStream in, OutputStream out) throws IOException {
        byte[] b = new byte[65536];
        for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
    }

    private void copy(File a, File b) throws IOException {
        if (a.isDirectory()) {
            File[] l = a.listFiles();
            if (l == null || (!b.mkdirs() && !b.isDirectory())) throw new IOException("Cannot copy " + a.getName());
            for (File f : l) copy(f, new File(b, f.getName()));
        } else {
            try (InputStream in = new FileInputStream(a); OutputStream out = new FileOutputStream(b)) { pipe(in, out); }
        }
    }

    private void remove(File f) throws IOException {
        File[] l = f.listFiles();
        if (l != null) for (File c : l) remove(c);
        if (!f.delete()) throw new IOException("Cannot delete " + f.getName());
    }

    private void move(File a, File b) throws IOException {
        if (!a.renameTo(b)) { copy(a, b); remove(a); }
    }

    private void zip(ZipOutputStream z, File f, String name) throws IOException {
        if (f.isDirectory()) {
            File[] l = f.listFiles();
            if (l != null) for (File c : l) zip(z, c, name + "/" + c.getName());
        } else {
            z.putNextEntry(new ZipEntry(name));
            try (InputStream in = new FileInputStream(f)) { pipe(in, z); }
            z.closeEntry();
        }
    }

    private Uri uri(File f) { return FileProvider.getUriForFile(getContext(), getContext().getPackageName() + ".fileprovider", f); }
    private String mime(File f) {
        String n = f.getName();
        String m = MimeTypeMap.getSingleton().getMimeTypeFromExtension(n.substring(n.lastIndexOf('.') + 1).toLowerCase());
        return n.toLowerCase().endsWith(".apk") ? "application/vnd.android.package-archive" : m == null ? "*/*" : m;
    }

    @PluginMethod
    public void run(final PluginCall call) {
        Runnable job = () -> {
            try { call.resolve(exec(call)); }
            catch (Throwable e) { call.reject(String.valueOf(e.getMessage())); }
        };
        if ("thumb".equals(call.getString("op"))) thumbs.execute(job); else new Thread(job).start();
    }

    private JSObject exec(PluginCall call) throws Exception {
        String op = call.getString("op"), path = call.getString("path", root().getPath()), name = call.getString("name", "");
        File f = new File(path);
        List<File> sel = new ArrayList<>();
        JSArray in = call.getArray("paths");
        if (in != null) for (int i = 0; i < in.length(); i++) sel.add(new File(in.getString(i)));
        List<File> out = new ArrayList<>();
        switch (op) {
            case "list": {
                File[] l = f.listFiles();
                if (l == null) throw new IOException("Cannot open folder. Allow file access in the Access tab.");
                out.addAll(Arrays.asList(l));
                break;
            }
            case "thumb":
                return thumb(f);
            case "cat":
            case "search": {
                List<Object[]> hit = new ArrayList<>();
                for (Object[] x : index()) {
                    String p = (String) x[0], n = p.substring(p.lastIndexOf('/') + 1);
                    boolean ok = op.equals("search") ? n.toLowerCase().contains(name.toLowerCase())
                            : name.equals("recent") || (name.equals("large") && (Long) x[1] > 25000000L) || type(n).equals(name)
                              || (name.equals("download") && p.startsWith(root().getPath() + "/Download/"));
                    if (ok) hit.add(x);
                }
                int k = name.equals("large") ? 1 : 2;
                hit.sort((x, y) -> Long.compare((Long) y[k], (Long) x[k]));
                for (Object[] x : hit) {
                    File g = new File((String) x[0]);
                    if (g.isFile()) out.add(g);
                    if (out.size() >= (name.equals("recent") ? 100 : 3000)) break;
                }
                break;
            }
            case "stats": {
                JSObject r = new JSObject();
                Map<String, Long> m = new HashMap<>();
                for (Object[] x : index()) {
                    String p = (String) x[0], t = type(p.substring(p.lastIndexOf('/') + 1));
                    if (!t.isEmpty() && p.startsWith(root().getPath() + "/")) m.put(t, m.getOrDefault(t, 0L) + (Long) x[1]);
                }
                for (Map.Entry<String, Long> x : m.entrySet()) r.put(x.getKey(), x.getValue().longValue());
                r.put("bin", sizeOf(trash()));
                return r;
            }
            case "dups": {
                Map<Long, List<File>> bySize = new HashMap<>();
                for (Object[] x : index()) {
                    long n = (Long) x[1];
                    File g = new File((String) x[0]);
                    if (n > 0 && n < 100000000L && g.isFile()) bySize.computeIfAbsent(n, q -> new ArrayList<>()).add(g);
                }
                for (List<File> group : bySize.values()) {
                    if (group.size() < 2) continue;
                    Map<String, List<File>> same = new HashMap<>();
                    for (File g : group) if (g.canRead()) same.computeIfAbsent(md5(g), q -> new ArrayList<>()).add(g);
                    for (List<File> l : same.values()) if (l.size() > 1) out.addAll(l);
                }
                break;
            }
            case "mkdir":
            case "newfile":
            case "rename": {
                if (name.isEmpty() || name.contains("/") || name.equals(".") || name.equals("..")) throw new IOException("Invalid name");
                File t = new File(op.equals("rename") ? f.getParentFile() : f, name);
                if (t.exists()) throw new IOException("Name already exists");
                if (!(op.equals("mkdir") ? t.mkdir() : op.equals("newfile") ? t.createNewFile() : f.renameTo(t))) throw new IOException("Failed");
                break;
            }
            case "copy":
            case "move":
                for (File x : sel) {
                    if ((f.getCanonicalPath() + "/").startsWith(x.getCanonicalPath() + "/")) throw new IOException("Cannot paste a folder into itself");
                    if (op.equals("move") && f.equals(x.getParentFile())) continue;
                    File t = free(new File(f, x.getName()));
                    if (op.equals("move")) move(x, t); else copy(x, t);
                }
                break;
            case "trash":
                trash().mkdirs();
                for (File x : sel) {
                    File t = free(new File(trash(), x.getName()));
                    move(x, t);
                    bin().edit().putString(t.getName(), x.getPath()).putLong("t:" + t.getName(), System.currentTimeMillis()).apply();
                }
                break;
            case "binlist": {
                File[] l = trash().listFiles();
                if (l != null) for (File x : l) {
                    long when = bin().getLong("t:" + x.getName(), System.currentTimeMillis());
                    if (System.currentTimeMillis() - when > 30L * 86400000L) remove(x); else out.add(x);
                }
                break;
            }
            case "empty": {
                File[] l = trash().listFiles();
                if (l != null) for (File x : l) remove(x);
                break;
            }
            case "restore":
                for (File x : sel) {
                    File t = new File(bin().getString(x.getName(), new File(root(), x.getName()).getPath()));
                    t.getParentFile().mkdirs();
                    move(x, free(t));
                }
                break;
            case "delete":
                for (File x : sel) remove(x);
                break;
            case "zip": {
                File t = free(new File(f, name.endsWith(".zip") ? name : name + ".zip"));
                try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(t))) {
                    for (File x : sel) zip(z, x, x.getName());
                }
                break;
            }
            case "unzip": {
                File dest = free(new File(f.getParentFile(), f.getName().replaceAll("(?i)\\.zip$", "") ));
                dest.mkdirs();
                try (ZipInputStream z = new ZipInputStream(new FileInputStream(f))) {
                    for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                        File t = new File(dest, e.getName());
                        if (!t.getCanonicalPath().startsWith(dest.getCanonicalPath() + "/")) throw new IOException("Unsafe zip");
                        if (e.isDirectory()) { t.mkdirs(); continue; }
                        t.getParentFile().mkdirs();
                        try (OutputStream o = new FileOutputStream(t)) { pipe(z, o); }
                    }
                }
                break;
            }
            case "open": {
                Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(uri(f), mime(f)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                go(Intent.createChooser(i, f.getName()));
                break;
            }
            case "share": {
                ArrayList<Uri> u = new ArrayList<>();
                for (File x : sel) if (x.isFile()) u.add(uri(x));
                if (u.isEmpty()) throw new IOException("Select files to share");
                Intent i = new Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                go(Intent.createChooser(i, "Share"));
                break;
            }
        }
        JSArray a = new JSArray();
        for (File x : out) a.put(info(x));
        JSObject r = new JSObject();
        r.put("files", a);
        return r;
    }
}
