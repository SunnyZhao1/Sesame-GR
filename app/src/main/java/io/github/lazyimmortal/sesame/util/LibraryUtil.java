package io.github.lazyimmortal.sesame.util;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import io.github.lazyimmortal.sesame.BuildConfig;
import io.github.lazyimmortal.sesame.hook.ApplicationHook;

public class LibraryUtil {
    private static final String TAG = LibraryUtil.class.getSimpleName();
    private static volatile boolean sesameLibraryLoaded;
    
    public static String getLibSesamePath(Context context) {
        String libSesamePath = null;
        try {
            libSesamePath = context.getPackageManager()
                                    .getApplicationInfo(BuildConfig.APPLICATION_ID, 0)
                                    .nativeLibraryDir + "/" + System.mapLibraryName("sesame");
        } catch (PackageManager.NameNotFoundException e) {
            Log.i(TAG, "未独立安装芝麻粒，尝试从内嵌模块加载原生库");
        }
        return libSesamePath;
    }

    public static synchronized boolean loadSesameLibrary(Context context) {
        if (sesameLibraryLoaded) {
            return true;
        }
        try {
            System.loadLibrary("sesame");
            sesameLibraryLoaded = true;
            return true;
        } catch (UnsatisfiedLinkError ignored) {
        }

        String installedLibraryPath = getLibSesamePath(context);
        if (!StringUtil.isEmpty(installedLibraryPath) && new File(installedLibraryPath).isFile()) {
            try {
                System.load(installedLibraryPath);
                sesameLibraryLoaded = true;
                return true;
            } catch (UnsatisfiedLinkError e) {
                Log.printStackTrace(TAG, e);
            }
        }

        String modulePath = ApplicationHook.getModulePath();
        if (StringUtil.isEmpty(modulePath)) {
            Log.error("无法加载芝麻粒原生库：未找到模块APK路径");
            return false;
        }
        for (String abi : Build.SUPPORTED_ABIS) {
            String entryName = "lib/" + abi + "/" + System.mapLibraryName("sesame");
            try (ZipFile moduleApk = new ZipFile(modulePath)) {
                ZipEntry entry = moduleApk.getEntry(entryName);
                if (entry == null) {
                    continue;
                }
                File library = extractLibrary(context, moduleApk, entry, abi);
                System.load(library.getAbsolutePath());
                sesameLibraryLoaded = true;
                return true;
            } catch (Exception | UnsatisfiedLinkError e) {
                Log.printStackTrace(TAG, e);
            }
        }
        Log.error("无法加载芝麻粒原生库：没有匹配设备架构的libsesame.so");
        return false;
    }

    private static File extractLibrary(Context context, ZipFile moduleApk, ZipEntry entry, String abi) throws Exception {
        File directory = new File(context.getCodeCacheDir(), "sesame-native");
        if (!directory.exists() && !directory.mkdirs()) {
            throw new IllegalStateException("无法创建原生库缓存目录");
        }
        File library = new File(directory, "libsesame-" + BuildConfig.VERSION_CODE + "-" + abi + ".so");
        if (library.isFile() && library.length() == entry.getSize()) {
            return library;
        }
        File temporary = new File(directory, library.getName() + ".tmp");
        try (InputStream input = moduleApk.getInputStream(entry);
             FileOutputStream output = new FileOutputStream(temporary)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
            output.getFD().sync();
        }
        if (library.exists() && !library.delete()) {
            throw new IllegalStateException("无法替换旧原生库");
        }
        if (!temporary.renameTo(library)) {
            throw new IllegalStateException("无法保存内嵌原生库");
        }
        library.setReadable(true, true);
        library.setExecutable(true, true);
        return library;
    }
    
    public static Boolean loadLibrary(String libraryName) {
        try {
            System.loadLibrary(libraryName);
            return true;
        } catch (UnsatisfiedLinkError e) {
            return false;
        }
    }
    
    private static native boolean libraryDoFarmTask(JSONObject task);
    public static Boolean doFarmTask(JSONObject task) {
        return libraryDoFarmTask(task);
    }
    /*
    // 重写 doFarmTask 方法，避免调用native方法
        public static Boolean doFarmTask(JSONObject task) {
            try {
                if (task == null) return false;
                
                String title = task.optString("title", "");
                String bizKey = task.optString("bizKey", "");
                
                Log.record("执行庄园任务: " + title + " (bizKey: " + bizKey + ")");
                
                // 对于特定任务类型，返回成功
                if (bizKey.contains("SIGN") || bizKey.contains("WATCH")) {
                    return true; // 签到和观看任务通常可以执行
                }
                
                // 默认返回false，避免执行未知任务
                Log.record("暂不支持的任务类型: " + bizKey);
                return false;
            } catch (Exception e) {
                Log.printStackTrace(TAG, e);
                return false;
            }
        }*/
        
        // 重写 doFarmDrawTimesTask 方法，避免调用native方法
        public static Boolean doFarmDrawTimesTask(JSONObject task) {
            try {
                if (task == null) return false;
                
                String taskId = task.optString("taskId", "");
                String title = task.optString("title", "");
                
                Log.record("执行抽奖任务: " + title + " (taskId: " + taskId + ")");
                
                // 抽奖任务通常可以执行
                return true;
            } catch (Exception e) {
                Log.printStackTrace(TAG, e);
                return false;
            }
        }
    
    
    /*
    // native code
    private static native boolean libraryCheckFarmTaskStatus(JSONObject task);
    public static Boolean checkFarmTaskStatus(JSONObject task) {
        return libraryCheckFarmTaskStatus(task); // 注释此行，重写实现
    }
    
    private static native boolean libraryDoFarmTask(JSONObject task);
    public static Boolean doFarmTask(JSONObject task) {
        return libraryDoFarmTask(task);
    }
    
    private static native boolean libraryDoFarmDrawTimesTask(JSONObject task);
    public static Boolean doFarmDrawTimesTask(JSONObject task) {
        return libraryDoFarmDrawTimesTask(task);
    }*/
    }
