package com.khatma.quran;

import android.content.Context;
import android.content.ComponentName;
import android.content.pm.PackageManager;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.util.Log;

import org.json.JSONObject;
import org.json.JSONArray;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Installs signed-by-hash web bundles without replacing the Quran PDF bundled in the APK.
 * The active bundle pointer is changed only after every expected file has been extracted.
 */
public final class IncrementalUpdateManager {
    private static final String TAG = "KhatmaUpdates";
    private static final String MANIFEST_URL =
        "https://github.com/souissimed2705-create/Khatma/releases/download/app-updates-v1/manifest.json";
    private static final String BUNDLE_URL =
        "https://github.com/souissimed2705-create/Khatma/releases/download/app-updates-v1/khatma-web-update.zip";
    private static final String ICON_MANIFEST_URL =
        "https://github.com/souissimed2705-create/Khatma/releases/download/app-updates-v1/launcher-icon.json";
    private static final String PREFS = "khatma_web_updates";
    private static final String ACTIVE_VERSION = "active_version";
    private static final int MAX_MANIFEST_BYTES = 64 * 1024;
    private static final int MAX_BUNDLE_BYTES = 20 * 1024 * 1024;
    private static final int MAX_FILE_BYTES = 8 * 1024 * 1024;
    private static final int MAX_TOTAL_UNPACKED = 18 * 1024 * 1024;
    private static final Set<String> ALLOWED = new HashSet<String>();

    static {
        ALLOWED.add("www/index.html");
        ALLOWED.add("www/pdf.mjs");
        ALLOWED.add("www/pdf.worker.mjs");
    }

    private IncrementalUpdateManager() {}

    public static boolean checkAndInstall(Context context) {
        checkAndApplyLauncherIcon(context);
        File bundle = null;
        File staging = null;
        try {
            JSONObject manifest = new JSONObject(readUrl(MANIFEST_URL, MAX_MANIFEST_BYTES));
            int version = manifest.getInt("versionCode");
            int minimumNative = manifest.optInt("minNativeVersionCode", 1);
            long expectedSize = manifest.optLong("zipSizeBytes", -1);
            String expectedHash = manifest.getString("sha256").toLowerCase();
            JSONArray fileList = manifest.getJSONArray("files");
            Set<String> expectedFiles = new HashSet<String>();
            for (int i = 0; i < fileList.length(); i++) {
                String name = fileList.getString(i);
                if (!ALLOWED.contains(name)) throw new IllegalArgumentException("Unsupported update file: " + name);
                expectedFiles.add(name);
            }
            if (expectedFiles.isEmpty()) throw new IllegalArgumentException("Update contains no changed files.");

            if (minimumNative > appVersionCode(context)) {
                Log.i(TAG, "Web update requires a newer app build.");
                return false;
            }

            SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            int active = prefs.getInt(ACTIVE_VERSION, 0);
            if (version <= active || version < 1) return false;
            if (expectedHash.length() != 64) throw new IllegalArgumentException("Invalid update checksum.");

            bundle = new File(context.getCacheDir(), "khatma-web-update.zip.part");
            long actualSize = download(BUNDLE_URL, bundle, MAX_BUNDLE_BYTES);
            if (expectedSize >= 0 && actualSize != expectedSize) {
                throw new IllegalStateException("Update bundle size mismatch.");
            }
            if (!expectedHash.equals(sha256(bundle))) {
                throw new IllegalStateException("Update checksum mismatch.");
            }

            File root = new File(context.getFilesDir(), "khatma-web/versions");
            if (!root.exists() && !root.mkdirs()) throw new IllegalStateException("Cannot create update folder.");
            staging = new File(root, ".staging-" + version);
            deleteRecursively(staging);
            if (!staging.mkdirs()) throw new IllegalStateException("Cannot create staging folder.");
            if (active > 0) {
                File previous = new File(root, String.valueOf(active));
                if (previous.isDirectory()) copyDirectory(previous, staging);
            }

            Set<String> extracted = new HashSet<String>();
            int total = 0;
            try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(new FileInputStream(bundle)))) {
                ZipEntry entry;
                byte[] buffer = new byte[16 * 1024];
                while ((entry = zip.getNextEntry()) != null) {
                    String name = entry.getName();
                    if (entry.isDirectory()) continue;
                    if (!ALLOWED.contains(name) || !expectedFiles.contains(name) || name.contains("..") || name.startsWith("/")) {
                        throw new IllegalStateException("Unexpected file in update bundle: " + name);
                    }
                    File out = new File(staging, name.substring("www/".length()));
                    File parent = out.getParentFile();
                    if (!parent.exists() && !parent.mkdirs()) throw new IllegalStateException("Cannot create update subfolder.");
                    int fileBytes = 0;
                    try (BufferedOutputStream stream = new BufferedOutputStream(new FileOutputStream(out))) {
                        int n;
                        while ((n = zip.read(buffer)) != -1) {
                            fileBytes += n;
                            total += n;
                            if (fileBytes > MAX_FILE_BYTES || total > MAX_TOTAL_UNPACKED) {
                                throw new IllegalStateException("Update bundle exceeds safety limits.");
                            }
                            stream.write(buffer, 0, n);
                        }
                    }
                    extracted.add(name);
                    zip.closeEntry();
                }
            }

            if (!extracted.containsAll(expectedFiles)) {
                throw new IllegalStateException("Update bundle is missing one or more declared files.");
            }
            for (String required : ALLOWED) {
                File requiredFile = new File(staging, required.substring("www/".length()));
                if (!requiredFile.isFile()) throw new IllegalStateException("The active web bundle is incomplete: " + required);
            }

            File target = new File(root, String.valueOf(version));
            deleteRecursively(target);
            if (!staging.renameTo(target)) throw new IllegalStateException("Could not activate update files.");
            // Commit the version pointer only after the complete bundle is safely in place.
            prefs.edit().putInt(ACTIVE_VERSION, version).apply();
            pruneOldVersions(root, version);
            Log.i(TAG, "Installed web update " + version + " (" + actualSize + " bytes).");
            return true;
        } catch (Exception error) {
            Log.w(TAG, "No web update installed; continuing with the last working copy.", error);
            return false;
        } finally {
            if (bundle != null && bundle.exists()) bundle.delete();
            if (staging != null && staging.exists()) deleteRecursively(staging);
        }
    }

    private static void checkAndApplyLauncherIcon(Context context) {
        try {
            JSONObject iconManifest = new JSONObject(readUrl(ICON_MANIFEST_URL, 8 * 1024));
            int version = iconManifest.getInt("versionCode");
            if (iconManifest.optInt("minNativeVersionCode", 1) > appVersionCode(context)) return;
            SharedPreferences prefs = context.getSharedPreferences("khatma_launcher_icon", Context.MODE_PRIVATE);
            if (version <= prefs.getInt("version", 0)) return;
            String alias = iconManifest.getString("alias");
            applyLauncherIcon(context, alias);
            prefs.edit().putInt("version", version).apply();
        } catch (Exception error) {
            Log.i(TAG, "No launcher icon update available; keeping the current icon.", error);
        }
    }

    private static void applyLauncherIcon(Context context, String alias) {
        if (!"page7".equals(alias) && !"page8".equals(alias)) {
            Log.w(TAG, "Ignoring unknown launcher icon alias.");
            return;
        }
        PackageManager pm = context.getPackageManager();
        ComponentName page7 = new ComponentName(context, context.getPackageName() + ".LauncherIconPage7");
        ComponentName page8 = new ComponentName(context, context.getPackageName() + ".LauncherIconPage8");
        int flags = PackageManager.DONT_KILL_APP;
        if ("page8".equals(alias)) {
            pm.setComponentEnabledSetting(page7, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, flags);
            pm.setComponentEnabledSetting(page8, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, flags);
        } else {
            pm.setComponentEnabledSetting(page8, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, flags);
            pm.setComponentEnabledSetting(page7, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, flags);
        }
        Log.i(TAG, "Launcher icon selected: " + alias);
    }

    public static File findUpdatedAsset(Context context, String relativePath) {
        if (relativePath == null || !ALLOWED.contains(relativePath)) return null;
        int version = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(ACTIVE_VERSION, 0);
        if (version < 1) return null;
        File file = new File(new File(new File(context.getFilesDir(), "khatma-web/versions"), String.valueOf(version)),
            relativePath.substring("www/".length()));
        return file.isFile() ? file : null;
    }

    public static String mimeType(String relativePath) {
        if (relativePath.endsWith(".html")) return "text/html";
        if (relativePath.endsWith(".mjs") || relativePath.endsWith(".js")) return "application/javascript";
        if (relativePath.endsWith(".css")) return "text/css";
        return "application/octet-stream";
    }

    private static int appVersionCode(Context context) throws Exception {
        android.content.pm.PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
        if (Build.VERSION.SDK_INT >= 28) return (int) info.getLongVersionCode();
        //noinspection deprecation
        return info.versionCode;
    }

    private static String readUrl(String address, int limit) throws Exception {
        HttpURLConnection connection = open(address);
        try (InputStream input = new BufferedInputStream(connection.getInputStream());
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int total = 0, n;
            while ((n = input.read(buffer)) != -1) {
                total += n;
                if (total > limit) throw new IllegalStateException("Manifest is too large.");
                output.write(buffer, 0, n);
            }
            return output.toString("UTF-8");
        } finally {
            connection.disconnect();
        }
    }

    private static long download(String address, File destination, int limit) throws Exception {
        HttpURLConnection connection = open(address);
        try (InputStream input = new BufferedInputStream(connection.getInputStream());
             FileOutputStream output = new FileOutputStream(destination)) {
            byte[] buffer = new byte[16 * 1024];
            long total = 0;
            int n;
            while ((n = input.read(buffer)) != -1) {
                total += n;
                if (total > limit) throw new IllegalStateException("Update bundle is too large.");
                output.write(buffer, 0, n);
            }
            output.getFD().sync();
            return total;
        } finally {
            connection.disconnect();
        }
    }

    private static HttpURLConnection open(String address) throws Exception {
        URL url = new URL(address);
        if (!"https".equalsIgnoreCase(url.getProtocol()) ||
            !("github.com".equalsIgnoreCase(url.getHost()) ||
              "release-assets.githubusercontent.com".equalsIgnoreCase(url.getHost()))) {
            throw new IllegalArgumentException("Update server is not trusted.");
        }
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setInstanceFollowRedirects(true);
        connection.setConnectTimeout(6000);
        connection.setReadTimeout(10000);
        connection.setRequestProperty("Cache-Control", "no-cache");
        connection.setRequestProperty("User-Agent", "Khatma-Android-Updater");
        return connection;
    }

    private static String sha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream input = new FileInputStream(file)) {
            byte[] buffer = new byte[16 * 1024];
            int n;
            while ((n = input.read(buffer)) != -1) digest.update(buffer, 0, n);
        }
        StringBuilder result = new StringBuilder();
        for (byte value : digest.digest()) result.append(String.format("%02x", value & 0xff));
        return result.toString();
    }


    private static void copyDirectory(File source, File destination) throws Exception {
        if (!destination.exists() && !destination.mkdirs()) throw new IllegalStateException("Cannot create copied update folder.");
        File[] children = source.listFiles();
        if (children == null) return;
        byte[] buffer = new byte[16 * 1024];
        for (File child : children) {
            File target = new File(destination, child.getName());
            if (child.isDirectory()) {
                copyDirectory(child, target);
            } else {
                try (InputStream input = new FileInputStream(child);
                     FileOutputStream output = new FileOutputStream(target)) {
                    int n;
                    while ((n = input.read(buffer)) != -1) output.write(buffer, 0, n);
                    output.getFD().sync();
                }
            }
        }
    }

    private static void pruneOldVersions(File root, int active) {
        File[] folders = root.listFiles();
        if (folders == null) return;
        for (File folder : folders) {
            if (!folder.isDirectory() || folder.getName().startsWith(".staging-")) continue;
            if (!folder.getName().equals(String.valueOf(active))) deleteRecursively(folder);
        }
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) deleteRecursively(child);
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
