package io.github.lazyimmortal.sesame.util;

import android.content.Context;
import android.os.Build;

import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import io.github.lazyimmortal.sesame.data.AppConfig;

public final class ConfigBundleUtil {
    private static final int BUFFER_SIZE = 8192;
    private static final int MAX_ENTRY_COUNT = 2000;
    private static final int MAX_PATH_DEPTH = 20;
    private static final long MAX_UNCOMPRESSED_SIZE = 100L * 1024L * 1024L;

    private ConfigBundleUtil() {
    }

    public static void exportAll(OutputStream outputStream) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(outputStream))) {
            addDirectory(zip, FileUtil.MAIN_DIRECTORY_FILE, "main/");
            File appConfigFile = AppConfig.getConfigFile();
            if (appConfigFile.exists()) {
                addFile(zip, appConfigFile, "app/appConfig.json");
            }
        }
    }

    public static void importAll(Context context, InputStream inputStream) throws IOException {
        File stagingDirectory = new File(context.getCacheDir(), "sesame-config-import");
        FileUtil.deleteFile(stagingDirectory);
        if (!stagingDirectory.mkdirs()) {
            throw new IOException("无法创建配置导入临时目录");
        }

        File backupFile = null;
        boolean importStarted = false;
        List<File> newlyCreatedTargets = new ArrayList<>();
        try {
            extractBundle(inputStream, stagingDirectory);
            validateBundle(stagingDirectory);
            backupFile = backupBeforeImport();
            collectNewTargets(new File(stagingDirectory, "main"), FileUtil.MAIN_DIRECTORY_FILE, newlyCreatedTargets);
            File importedAppConfig = new File(stagingDirectory, "app/appConfig.json");
            if (importedAppConfig.exists() && !AppConfig.getConfigFile().exists()) {
                newlyCreatedTargets.add(AppConfig.getConfigFile());
            }
            importStarted = true;
            applyStagedBundle(stagingDirectory);
        } catch (IOException importError) {
            if (importStarted && backupFile != null) {
                try {
                    Collections.reverse(newlyCreatedTargets);
                    for (File target : newlyCreatedTargets) {
                        if (target.exists() && !FileUtil.deleteFile(target)) {
                            throw new IOException("无法删除导入新增文件: " + target.getPath());
                        }
                    }
                    FileUtil.deleteFile(stagingDirectory);
                    if (!stagingDirectory.mkdirs()) {
                        throw new IOException("无法创建配置回滚临时目录");
                    }
                    try (InputStream backupInput = new FileInputStream(backupFile)) {
                        extractBundle(backupInput, stagingDirectory);
                    }
                    validateBundle(stagingDirectory);
                    applyStagedBundle(stagingDirectory);
                } catch (IOException rollbackError) {
                    importError.addSuppressed(rollbackError);
                    Log.error("配置导入失败，自动回滚也失败: " + rollbackError.getMessage());
                }
            }
            throw importError;
        } finally {
            FileUtil.deleteFile(stagingDirectory);
        }
    }

    private static void addDirectory(ZipOutputStream zip, File directory, String entryPrefix) throws IOException {
        File[] files = directory.listFiles();
        if (files == null) {
            return;
        }
        for (File file : files) {
            if (file.equals(FileUtil.LOG_DIRECTORY_FILE) || file.getName().equals("bak") || file.getName().endsWith(".tmp")) {
                continue;
            }
            String entryName = entryPrefix + file.getName();
            if (file.isDirectory()) {
                addDirectory(zip, file, entryName + "/");
            } else {
                addFile(zip, file, entryName);
            }
        }
    }

    private static void addFile(ZipOutputStream zip, File file, String entryName) throws IOException {
        zip.putNextEntry(new ZipEntry(entryName));
        try (InputStream input = new BufferedInputStream(new FileInputStream(file))) {
            copy(input, zip);
        }
        zip.closeEntry();
    }

    private static void extractBundle(InputStream inputStream, File stagingDirectory) throws IOException {
        int entryCount = 0;
        long totalSize = 0;
        String stagingPath = stagingDirectory.getCanonicalPath() + File.separator;
        try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(inputStream))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (++entryCount > MAX_ENTRY_COUNT) {
                    throw new IOException("配置包文件数量过多");
                }
                if (entry.getName().split("/").length > MAX_PATH_DEPTH) {
                    throw new IOException("配置包目录层级过深");
                }
                File outputFile = new File(stagingDirectory, entry.getName());
                if (!outputFile.getCanonicalPath().startsWith(stagingPath)) {
                    throw new IOException("配置包包含非法路径");
                }
                if (entry.isDirectory()) {
                    if (!outputFile.exists() && !outputFile.mkdirs()) {
                        throw new IOException("无法创建导入目录");
                    }
                } else {
                    File parent = outputFile.getParentFile();
                    if (parent != null && !parent.exists() && !parent.mkdirs()) {
                        throw new IOException("无法创建导入目录");
                    }
                    try (OutputStream output = new BufferedOutputStream(new FileOutputStream(outputFile))) {
                        byte[] buffer = new byte[BUFFER_SIZE];
                        int length;
                        while ((length = zip.read(buffer)) != -1) {
                            totalSize += length;
                            if (totalSize > MAX_UNCOMPRESSED_SIZE) {
                                throw new IOException("配置包解压后过大");
                            }
                            output.write(buffer, 0, length);
                        }
                    }
                }
                zip.closeEntry();
            }
        }
    }

    private static void validateBundle(File stagingDirectory) throws IOException {
        File mainDirectory = new File(stagingDirectory, "main");
        if (!mainDirectory.isDirectory()) {
            throw new IOException("不是有效的芝麻粒配置包");
        }
        int validConfigCount = validateConfigFiles(mainDirectory);
        if (validConfigCount == 0) {
            throw new IOException("配置包中没有config_v2.json");
        }
    }

    private static int validateConfigFiles(File file) throws IOException {
        if (file.isDirectory()) {
            int count = 0;
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    count += validateConfigFiles(child);
                }
            }
            return count;
        }
        if (!"config_v2.json".equals(file.getName())) {
            return 0;
        }
        String json = FileUtil.readFromFile(file);
        try {
            new JSONObject(json);
            return 1;
        } catch (Exception e) {
            throw new IOException("配置包包含无效配置: " + file.getPath(), e);
        }
    }

    private static File backupBeforeImport() throws IOException {
        String time = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.getDefault()).format(new Date());
        File backupFile = new File(FileUtil.getBackupDirectoryFile(), "all_config_before_import_" + time + ".zip");
        try (OutputStream output = new FileOutputStream(backupFile)) {
            exportAll(output);
        }
        return backupFile;
    }

    private static void applyStagedBundle(File stagingDirectory) throws IOException {
        mergeDirectory(new File(stagingDirectory, "main"), FileUtil.MAIN_DIRECTORY_FILE);
        File importedAppConfig = new File(stagingDirectory, "app/appConfig.json");
        if (importedAppConfig.exists()) {
            copyAtomically(importedAppConfig, AppConfig.getConfigFile());
        }
    }

    private static void collectNewTargets(File source, File destination, List<File> targets) {
        if (!destination.exists()) {
            targets.add(destination);
            return;
        }
        if (!source.isDirectory()) {
            return;
        }
        File[] files = source.listFiles();
        if (files == null) {
            return;
        }
        for (File file : files) {
            collectNewTargets(file, new File(destination, file.getName()), targets);
        }
    }

    private static void mergeDirectory(File source, File destination) throws IOException {
        File[] files = source.listFiles();
        if (files == null) {
            return;
        }
        if (!destination.exists() && !destination.mkdirs()) {
            throw new IOException("无法创建配置目录: " + destination.getPath());
        }
        for (File file : files) {
            File target = new File(destination, file.getName());
            if (file.isDirectory()) {
                mergeDirectory(file, target);
            } else {
                copyAtomically(file, target);
            }
        }
    }

    private static void copyAtomically(File source, File destination) throws IOException {
        File parent = destination.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("无法创建配置目录: " + parent.getPath());
        }
        File tempFile = new File(parent, destination.getName() + ".import.tmp");
        try (InputStream input = new FileInputStream(source);
             OutputStream output = new FileOutputStream(tempFile)) {
            copy(input, output);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Files.move(tempFile.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            return;
        }

        File oldFile = new File(parent, destination.getName() + ".import.old");
        if (oldFile.exists() && !oldFile.delete()) {
            throw new IOException("无法清理旧配置临时文件: " + oldFile.getPath());
        }
        if (destination.exists() && !destination.renameTo(oldFile)) {
            throw new IOException("无法暂存当前配置文件: " + destination.getPath());
        }
        if (tempFile.renameTo(destination)) {
            if (oldFile.exists() && !oldFile.delete()) {
                Log.i("ConfigBundleUtil", "旧配置临时文件清理失败: " + oldFile.getPath());
            }
            return;
        }
        if (oldFile.exists() && !oldFile.renameTo(destination)) {
            Log.error("配置导入失败且无法恢复原文件: " + destination.getPath());
        }
        throw new IOException("无法写入配置文件: " + destination.getPath());
    }

    private static void copy(InputStream input, OutputStream output) throws IOException {
        byte[] buffer = new byte[BUFFER_SIZE];
        int length;
        while ((length = input.read(buffer)) != -1) {
            output.write(buffer, 0, length);
        }
    }
}
