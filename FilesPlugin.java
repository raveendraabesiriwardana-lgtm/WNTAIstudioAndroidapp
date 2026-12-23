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
    public void status(PluginCall call) {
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
        return o;
    }

    private void walk(File d, List<File> out) {
        File[] l = d.listFiles();
        if (l == null) return;
        for (File f : l) {
            if (f.getName().startsWith(".")) continue;
            if (f.isDirectory()) { if (!f.getPath().endsWith("/Android/data") && !f.getPath().endsWith("/Android/obb")) walk(f, out); }
            else out.add(f);
        }
    }

    private String type(String n) {
        String e = n.substring(n.lastIndexOf('.') + 1).toLowerCase();
        if (Arrays.asList("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic").contains(e)) return "image";
        if (Arrays.asList("mp4", "mkv", "3gp", "webm", "mov", "avi").contains(e)) return "video";
        if (Arrays.asList("mp3", "m4a", "wav", "ogg", "flac", "aac", "opus", "amr").contains(e)) return "audio";
        if (Arrays.asList("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "html", "zip").contains(e)) return "doc";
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
        new Thread(() -> {
            try { call.resolve(exec(call)); }
            catch (Exception e) { call.reject(String.valueOf(e.getMessage())); }
        }).start();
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
            case "cat":
            case "search": {
                List<File> all = new ArrayList<>();
                walk(f, all);
                for (File x : all) {
                    boolean ok = op.equals("search") ? x.getName().toLowerCase().contains(name.toLowerCase())
                            : name.equals("recent") || name.equals("large") || type(x.getName()).equals(name)
                              || (name.equals("download") && x.getPath().startsWith(root().getPath() + "/Download/"));
                    if (ok) out.add(x);
                }
                if (name.equals("large")) out.sort((a, b) -> Long.compare(b.length(), a.length()));
                else out.sort((a, b) -> Long.compare(b.lastModified(), a.lastModified()));
                if (out.size() > 500) out = out.subList(0, 500);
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
                    bin().edit().putString(t.getName(), x.getPath()).apply();
                }
                break;
            case "binlist": {
                File[] l = trash().listFiles();
                if (l != null) out.addAll(Arrays.asList(l));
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
