package io.github.lazyimmortal.sesame.hook;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.Fragment;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.fasterxml.jackson.core.type.TypeReference;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import io.github.lazyimmortal.sesame.BuildConfig;
import io.github.lazyimmortal.sesame.data.AppConfig;
import io.github.lazyimmortal.sesame.data.ConfigV2;
import io.github.lazyimmortal.sesame.data.ModelConfig;
import io.github.lazyimmortal.sesame.data.ModelField;
import io.github.lazyimmortal.sesame.data.ModelFields;
import io.github.lazyimmortal.sesame.data.task.ModelTask;
import io.github.lazyimmortal.sesame.ui.dto.ModelDto;
import io.github.lazyimmortal.sesame.ui.dto.ModelFieldInfoDto;
import io.github.lazyimmortal.sesame.ui.dto.ModelFieldShowDto;
import io.github.lazyimmortal.sesame.util.ConfigBundleUtil;
import io.github.lazyimmortal.sesame.util.FileUtil;
import io.github.lazyimmortal.sesame.util.JsonUtil;
import io.github.lazyimmortal.sesame.util.Log;
import io.github.lazyimmortal.sesame.util.PermissionUtil;
import io.github.lazyimmortal.sesame.util.StringUtil;
import io.github.lazyimmortal.sesame.util.idMap.UserIdMap;

public class EmbeddedSettingsEntry implements SimplePageManager.ActivityFocusHandler {
    private static final String TAG = "sesame_embedded_settings";
    private static final String SETTINGS_URL = "https://sesame.local/web/index.html";
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final int MAX_LOG_BYTES = 512 * 1024;
    private static volatile long settingsNavigationPendingUntil;
    private static WeakReference<Activity> settingsNavigationSourceActivity;
    private static WeakReference<Activity> settingsNavigationActivity;

    @Override
    public boolean handleActivity(Activity activity, SimpleViewImage root) {
        return attachTo(activity);
    }

    public static boolean attachTo(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return true;
        }
        attachNow(activity);
        MAIN_HANDLER.postDelayed(() -> attachNow(activity), 500);
        MAIN_HANDLER.postDelayed(() -> attachNow(activity), 1500);
        MAIN_HANDLER.postDelayed(() -> attachNow(activity), 3000);
        return true;
    }

    private static void attachNow(Activity activity) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        View decorView = activity.getWindow().getDecorView();
        if (!(decorView instanceof ViewGroup)) {
            return;
        }
        ViewGroup content = (ViewGroup) decorView;
        boolean settingsPage = isAlipaySettingsPage(activity, content);
        View existing = content.findViewWithTag(TAG);
        if (!settingsPage) {
            if (existing != null) {
                existing.setVisibility(View.GONE);
            }
            return;
        }
        if (existing != null) {
            existing.setVisibility(View.VISIBLE);
            existing.bringToFront();
            existing.setElevation(dp(activity, 8));
            return;
        }
        TextView entry = new EmbeddedSettingsEntry().createEntryButton(activity);
        try {
            content.addView(entry);
            entry.bringToFront();
            Log.i(TAG, "已添加内嵌入口: " + activity.getClass().getName());
        } catch (RuntimeException e) {
            Log.printStackTrace(TAG, e);
        }
    }

    private static boolean isAlipaySettingsPage(Activity activity, View root) {
        String className = activity.getClass().getName().toLowerCase(Locale.ROOT);
        CharSequence activityTitle = activity.getTitle();
        boolean hasSettingsTitle = activityTitle != null
                && "设置".equals(activityTitle.toString().trim());
        if (!hasSettingsTitle) {
            hasSettingsTitle = containsExactText(root, "设置");
        }
        boolean settingsActivity = className.contains("setting") || className.contains("settings");
        int settingAnchors = 0;
        String[] anchors = {
                "账号与安全", "支付设置", "隐私", "通用", "安全中心",
                "新消息通知", "语言", "字体大小", "关于", "帮助与反馈"
        };
        for (String anchor : anchors) {
            if (containsText(root, anchor)) {
                settingAnchors++;
            }
        }
        Activity navigationActivity = settingsNavigationActivity == null
                ? null : settingsNavigationActivity.get();
        boolean navigationFallback = System.currentTimeMillis() < settingsNavigationPendingUntil
                && navigationActivity == activity;
        boolean matched = hasSettingsTitle || (settingsActivity && settingAnchors > 0)
                || navigationFallback;
        if (matched) {
            Log.i(TAG, "识别支付宝设置页: " + activity.getClass().getName()
                    + ", title=" + activityTitle + ", anchors=" + settingAnchors
                    + ", navigationFallback=" + navigationFallback);
        }
        return matched;
    }

    public static void onPossibleSettingsClick(View view) {
        if (!isSettingsNavigationView(view)) {
            return;
        }
        settingsNavigationPendingUntil = System.currentTimeMillis() + 10_000;
        settingsNavigationSourceActivity = new WeakReference<>(SimplePageManager.getTopActivity());
        settingsNavigationActivity = null;
        Log.i(TAG, "检测到支付宝设置入口点击");
        scheduleAttachToTopActivity(400);
        scheduleAttachToTopActivity(1000);
        scheduleAttachToTopActivity(2000);
        scheduleAttachToTopActivity(3500);
    }

    private static void scheduleAttachToTopActivity(long delayMillis) {
        MAIN_HANDLER.postDelayed(() -> {
            Activity activity = SimplePageManager.getTopActivity();
            if (activity != null) {
                if (settingsNavigationActivity == null || settingsNavigationActivity.get() == null) {
                    Activity source = settingsNavigationSourceActivity == null
                            ? null : settingsNavigationSourceActivity.get();
                    if (activity != source || delayMillis >= 1000) {
                        settingsNavigationActivity = new WeakReference<>(activity);
                    }
                }
                attachNow(activity);
            }
        }, delayMillis);
    }

    private static boolean isSettingsNavigationView(View view) {
        if (view == null) {
            return false;
        }
        if (hasExactOwnText(view, "设置")) {
            return true;
        }
        try {
            if (view.getId() != View.NO_ID) {
                String resourceName = view.getResources().getResourceEntryName(view.getId());
                return resourceName != null
                        && resourceName.toLowerCase(Locale.ROOT).contains("setting");
            }
        } catch (RuntimeException ignored) {
        }
        return false;
    }

    private static boolean hasExactOwnText(View view, String target) {
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null && target.equals(text.toString().trim())) {
                return true;
            }
        }
        CharSequence description = view.getContentDescription();
        return description != null && target.equals(description.toString().trim());
    }

    private static boolean containsExactText(View view, String target) {
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null && target.equals(text.toString().trim())) {
                return true;
            }
        }
        CharSequence description = view.getContentDescription();
        if (description != null && target.equals(description.toString().trim())) {
            return true;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (containsExactText(group.getChildAt(i), target)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean containsText(View view, String target) {
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null && text.toString().contains(target)) {
                return true;
            }
        }
        CharSequence description = view.getContentDescription();
        if (description != null && description.toString().contains(target)) {
            return true;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (containsText(group.getChildAt(i), target)) {
                    return true;
                }
            }
        }
        return false;
    }

    private TextView createEntryButton(Activity activity) {
        TextView entry = new TextView(activity);
        entry.setTag(TAG);
        entry.setText("芝麻粒");
        entry.setTextColor(Color.rgb(22, 119, 255));
        entry.setTextSize(16);
        entry.setGravity(Gravity.CENTER);
        entry.setElevation(dp(activity, 8));

        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.WHITE);
        background.setCornerRadius(dp(activity, 8));
        background.setStroke(dp(activity, 1), Color.rgb(220, 224, 230));
        entry.setBackground(background);

        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 52));
        params.gravity = Gravity.BOTTOM;
        params.setMargins(dp(activity, 16), 0, dp(activity, 16), dp(activity, 20));
        entry.setLayoutParams(params);
        entry.setOnClickListener(v -> showDashboard(activity));
        return entry;
    }

    private void showDashboard(Activity activity) {
        String userId = UserIdMap.getCurrentUid();
        Dialog dialog = new Dialog(activity, android.R.style.Theme_Material_Light_NoActionBar);
        LinearLayout dashboard = new LinearLayout(activity);
        dashboard.setOrientation(LinearLayout.VERTICAL);
        dashboard.setPadding(dp(activity, 18), dp(activity, 20), dp(activity, 18), dp(activity, 24));

        TextView title = createText(activity, "芝麻粒 " + BuildConfig.VERSION_NAME, 23, Color.rgb(22, 119, 255));
        title.setGravity(Gravity.CENTER);
        dashboard.addView(title, matchWrap());

        TextView account = createText(activity,
                StringUtil.isEmpty(userId) ? "当前支付宝账号：尚未获取" : "当前支付宝账号：" + userId,
                14, Color.DKGRAY);
        account.setPadding(0, dp(activity, 8), 0, dp(activity, 8));
        dashboard.addView(account, matchWrap());

        boolean[] currentAccountOnly = {false};
        RadioGroup scope = new RadioGroup(activity);
        scope.setOrientation(RadioGroup.HORIZONTAL);
        RadioButton allAccounts = new RadioButton(activity);
        allAccounts.setId(View.generateViewId());
        allAccounts.setText("全部账号日志");
        RadioButton currentAccount = new RadioButton(activity);
        currentAccount.setId(View.generateViewId());
        currentAccount.setText("当前账号日志");
        allAccounts.setChecked(true);
        scope.addView(allAccounts, weightedWrap());
        scope.addView(currentAccount, weightedWrap());
        scope.setOnCheckedChangeListener((group, checkedId) ->
                currentAccountOnly[0] = checkedId == currentAccount.getId());
        dashboard.addView(scope, matchWrap());

        addDashboardButton(activity, dashboard, "任务设置", () -> showSettings(activity));
        addDashboardButton(activity, dashboard, "权限检查", () -> showPermissionCenter(activity));
        addDashboardButton(activity, dashboard, "森林记录", () ->
                showScopedLog(activity, "森林记录", "forest", userId, currentAccountOnly[0]));
        addDashboardButton(activity, dashboard, "庄园记录", () ->
                showScopedLog(activity, "庄园记录", "farm", userId, currentAccountOnly[0]));
        addDashboardButton(activity, dashboard, "其他记录", () ->
                showScopedLog(activity, "其他记录", "other", userId, currentAccountOnly[0]));
        addDashboardButton(activity, dashboard, "异常请求", () ->
                showScopedLog(activity, "异常请求", "risk", userId, currentAccountOnly[0]));
        addDashboardButton(activity, dashboard, "全部记录", () ->
                showScopedLog(activity, "全部记录", "record", userId, currentAccountOnly[0]));
        addDashboardButton(activity, dashboard, "错误日志", () ->
                showLog(activity, "错误日志", FileUtil.getErrorLogFile()));
        addDashboardButton(activity, dashboard, "调试日志", () ->
                showLog(activity, "调试日志", FileUtil.getDebugLogFile()));
        addDashboardButton(activity, dashboard, "运行日志", () ->
                showLog(activity, "运行日志", FileUtil.getRuntimeLogFile()));
        addDashboardButton(activity, dashboard, "导出全部配置", () -> DocumentPickerFragment.startExport(activity));
        addDashboardButton(activity, dashboard, "导入全部配置", () -> DocumentPickerFragment.startImport(activity));
        addDashboardButton(activity, dashboard, "关闭", dialog::dismiss);

        ScrollView scrollView = new ScrollView(activity);
        scrollView.addView(dashboard);
        dialog.setContentView(scrollView);
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }
    }

    private static void showScopedLog(Activity activity, String title, String logName,
                                      String userId, boolean currentAccountOnly) {
        if (currentAccountOnly && StringUtil.isEmpty(userId)) {
            Toast.makeText(activity, "当前支付宝账号尚未获取", Toast.LENGTH_SHORT).show();
            return;
        }
        showLog(activity, title, getLogFile(logName, currentAccountOnly ? userId : null));
    }

    private static File getLogFile(String logName, String userId) {
        switch (logName) {
            case "forest":
                return userId == null ? FileUtil.getForestLogFile() : FileUtil.getForestLogFile(userId);
            case "farm":
                return userId == null ? FileUtil.getFarmLogFile() : FileUtil.getFarmLogFile(userId);
            case "other":
                return userId == null ? FileUtil.getOtherLogFile() : FileUtil.getOtherLogFile(userId);
            case "risk":
                return userId == null ? FileUtil.getRiskLogFile() : FileUtil.getRiskLogFile(userId);
            case "record":
                return userId == null ? FileUtil.getRecordLogFile() : FileUtil.getRecordLogFile(userId);
            default:
                throw new IllegalArgumentException("Unsupported log type: " + logName);
        }
    }

    private static void showPermissionCenter(Activity activity) {
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(activity, 16), dp(activity, 8), dp(activity, 16), dp(activity, 8));

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("支付宝权限检查")
                .setView(content)
                .setPositiveButton("关闭", null)
                .create();

        Runnable refresh = () -> {
            if (!dialog.isShowing()) {
                return;
            }
            content.removeAllViews();
            addPermissionRow(activity, content, "文件访问权限",
                    PermissionUtil.checkFilePermissions(activity),
                    () -> PermissionUtil.checkOrRequestFilePermissions(activity));
            addPermissionRow(activity, content, "闹钟与提醒权限",
                    PermissionUtil.checkAlarmPermissions(activity),
                    () -> PermissionUtil.checkOrRequestAlarmPermissions(activity));
            addPermissionRow(activity, content, "忽略电池优化",
                    PermissionUtil.checkBatteryPermissions(),
                    () -> PermissionUtil.checkOrRequestBatteryPermissions(activity));
        };

        dialog.setOnShowListener(ignored -> {
            refresh.run();
            Button close = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (close != null) {
                close.setOnClickListener(v -> dialog.dismiss());
            }
        });
        dialog.show();

        Runnable autoRefresh = new Runnable() {
            @Override
            public void run() {
                if (!dialog.isShowing()) {
                    return;
                }
                refresh.run();
                MAIN_HANDLER.postDelayed(this, 1000);
            }
        };
        MAIN_HANDLER.postDelayed(autoRefresh, 1000);
    }

    private static void addPermissionRow(Activity activity, LinearLayout parent, String name,
                                         boolean granted, Runnable request) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(activity, 6), 0, dp(activity, 6));

        TextView status = createText(activity,
                name + "\n" + (granted ? "已授权" : "未授权"),
                15, granted ? Color.rgb(30, 150, 80) : Color.rgb(210, 70, 60));
        row.addView(status, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        Button action = new Button(activity);
        action.setAllCaps(false);
        action.setText(granted ? "已完成" : "去授权");
        action.setEnabled(!granted);
        action.setOnClickListener(v -> request.run());
        row.addView(action, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        parent.addView(row, matchWrap());
    }

    private static void showLog(Activity activity, String title, File file) {
        TextView content = createText(activity, readLogTail(file), 13, Color.BLACK);
        content.setTextIsSelectable(true);
        content.setPadding(dp(activity, 12), dp(activity, 8), dp(activity, 12), dp(activity, 8));
        ScrollView scrollView = new ScrollView(activity);
        scrollView.addView(content);
        new AlertDialog.Builder(activity)
                .setTitle(title)
                .setView(scrollView)
                .setNeutralButton("清空", (dialog, which) -> {
                    if (!FileUtil.write2File("", file)) {
                        Toast.makeText(activity, "日志清空失败", Toast.LENGTH_SHORT).show();
                    }
                })
                .setPositiveButton("关闭", null)
                .show();
    }

    private static String readLogTail(File file) {
        if (file == null || !file.exists() || file.length() == 0) {
            return "暂无记录";
        }
        try (RandomAccessFile input = new RandomAccessFile(file, "r")) {
            long start = Math.max(0, input.length() - MAX_LOG_BYTES);
            input.seek(start);
            byte[] data = new byte[(int) (input.length() - start)];
            input.readFully(data);
            String text = new String(data, StandardCharsets.UTF_8);
            return start == 0 ? text : "仅显示日志末尾 512 KB\n\n" + text;
        } catch (Exception e) {
            Log.printStackTrace(TAG, e);
            return "日志读取失败：" + e.getMessage();
        }
    }

    private static void addDashboardButton(Activity activity, LinearLayout parent, String text, Runnable action) {
        Button button = new Button(activity);
        button.setText(text);
        button.setAllCaps(false);
        button.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams params = matchWrap();
        params.setMargins(0, dp(activity, 4), 0, dp(activity, 4));
        parent.addView(button, params);
    }

    private static TextView createText(Activity activity, String text, int textSize, int color) {
        TextView view = new TextView(activity);
        view.setText(text);
        view.setTextSize(textSize);
        view.setTextColor(color);
        return view;
    }

    private static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private static LinearLayout.LayoutParams weightedWrap() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
    }

    public static class DocumentPickerFragment extends Fragment {
        private static final String FRAGMENT_TAG = "sesame_document_picker";
        private static final int REQUEST_EXPORT = 9811;
        private static final int REQUEST_IMPORT = 9812;

        static void startExport(Activity activity) {
            DocumentPickerFragment fragment = getOrCreate(activity);
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/zip");
            String date = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.getDefault()).format(new Date());
            intent.putExtra(Intent.EXTRA_TITLE, "Sesame-all-config-" + date + ".zip");
            fragment.startActivityForResult(intent, REQUEST_EXPORT);
        }

        static void startImport(Activity activity) {
            DocumentPickerFragment fragment = getOrCreate(activity);
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/zip");
            fragment.startActivityForResult(intent, REQUEST_IMPORT);
        }

        private static DocumentPickerFragment getOrCreate(Activity activity) {
            Fragment existing = activity.getFragmentManager().findFragmentByTag(FRAGMENT_TAG);
            if (existing instanceof DocumentPickerFragment) {
                return (DocumentPickerFragment) existing;
            }
            DocumentPickerFragment fragment = new DocumentPickerFragment();
            activity.getFragmentManager().beginTransaction()
                    .add(fragment, FRAGMENT_TAG)
                    .commitAllowingStateLoss();
            activity.getFragmentManager().executePendingTransactions();
            return fragment;
        }

        @Override
        public void onActivityResult(int requestCode, int resultCode, Intent data) {
            super.onActivityResult(requestCode, resultCode, data);
            Activity activity = getActivity();
            if (activity == null || resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
                return;
            }
            Uri uri = data.getData();
            if (requestCode == REQUEST_EXPORT) {
                exportConfig(activity, uri);
            } else if (requestCode == REQUEST_IMPORT) {
                new AlertDialog.Builder(activity)
                        .setTitle("导入全部配置")
                        .setMessage("导入会覆盖现有配置，导入前会自动创建备份。是否继续？")
                        .setNegativeButton("取消", null)
                        .setPositiveButton("继续", (dialog, which) -> importConfig(activity, uri))
                        .show();
            }
        }

        private static void exportConfig(Activity activity, Uri uri) {
            new Thread(() -> {
                try (OutputStream output = activity.getContentResolver().openOutputStream(uri)) {
                    if (output == null) {
                        throw new IllegalStateException("无法打开导出文件");
                    }
                    ConfigBundleUtil.exportAll(output);
                    showToast(activity, "全部配置导出成功");
                } catch (Exception e) {
                    Log.printStackTrace(TAG, e);
                    showToast(activity, "全部配置导出失败：" + e.getMessage());
                }
            }, "Sesame-Embedded-Config-Export").start();
        }

        private static void importConfig(Activity activity, Uri uri) {
            new Thread(() -> {
                try (InputStream input = activity.getContentResolver().openInputStream(uri)) {
                    if (input == null) {
                        throw new IllegalStateException("无法打开导入文件");
                    }
                    ConfigBundleUtil.importAll(activity, input);
                    AppConfig.load();
                    String userId = UserIdMap.getCurrentUid();
                    if (!StringUtil.isEmpty(userId)) {
                        ConfigV2.load(userId);
                    }
                    ApplicationHook.restartByBroadcast();
                    showToast(activity, "全部配置导入成功，已重新加载");
                } catch (Exception e) {
                    Log.printStackTrace(TAG, e);
                    showToast(activity, "全部配置导入失败：" + e.getMessage());
                }
            }, "Sesame-Embedded-Config-Import").start();
        }

        private static void showToast(Activity activity, String message) {
            activity.runOnUiThread(() -> Toast.makeText(activity, message, Toast.LENGTH_LONG).show());
        }
    }

    @SuppressLint({"SetJavaScriptEnabled", "JavascriptInterface"})
    private void showSettings(Activity activity) {
        String userId = UserIdMap.getCurrentUid();
        if (StringUtil.isEmpty(userId) || ModelTask.getModelConfigMap().isEmpty()) {
            Toast.makeText(activity, "芝麻粒尚未完成加载，请稍后重试", Toast.LENGTH_SHORT).show();
            return;
        }
        String modulePath = ApplicationHook.getModulePath();
        if (StringUtil.isEmpty(modulePath)) {
            Toast.makeText(activity, "未找到内嵌模块资源", Toast.LENGTH_SHORT).show();
            return;
        }

        Dialog dialog = new Dialog(activity, android.R.style.Theme_Material_Light_NoActionBar);
        FrameLayout container = new FrameLayout(activity);
        WebView webView = new WebView(activity);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDefaultTextEncodingName("UTF-8");
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        webView.addJavascriptInterface(new SettingsBridge(), "HOOK");
        webView.setWebViewClient(new ModuleAssetWebViewClient(modulePath));
        container.addView(webView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        TextView close = new TextView(activity);
        close.setText("×");
        close.setTextColor(Color.WHITE);
        close.setTextSize(28);
        close.setGravity(Gravity.CENTER);
        close.setElevation(dp(activity, 12));
        GradientDrawable closeBackground = new GradientDrawable();
        closeBackground.setColor(Color.rgb(90, 90, 90));
        closeBackground.setShape(GradientDrawable.OVAL);
        close.setBackground(closeBackground);
        FrameLayout.LayoutParams closeParams = new FrameLayout.LayoutParams(dp(activity, 44), dp(activity, 44));
        closeParams.gravity = Gravity.END | Gravity.TOP;
        closeParams.setMargins(0, dp(activity, 12), dp(activity, 12), 0);
        AtomicBoolean closing = new AtomicBoolean(false);
        close.setOnClickListener(v -> commitSettingsAndClose(webView, dialog, userId, activity, closing));
        container.addView(close, closeParams);
        dialog.setContentView(container);
        dialog.setOnKeyListener((ignored, keyCode, event) -> {
            if (keyCode == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_UP) {
                commitSettingsAndClose(webView, dialog, userId, activity, closing);
                return true;
            }
            return false;
        });
        dialog.setOnDismissListener(ignored -> webView.destroy());
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }
        webView.loadUrl(SETTINGS_URL);
    }

    private void commitSettingsAndClose(WebView webView, Dialog dialog, String userId,
                                        Activity activity, AtomicBoolean closing) {
        if (!closing.compareAndSet(false, true)) {
            return;
        }
        AtomicBoolean completed = new AtomicBoolean(false);
        Runnable finish = () -> {
            if (!completed.compareAndSet(false, true)) {
                return;
            }
            saveAndReload(userId, activity);
            dialog.dismiss();
        };
        webView.evaluateJavascript(
                "(function(){if(window.handleData){window.handleData();}return true;})()",
                ignored -> finish.run());
        MAIN_HANDLER.postDelayed(() -> {
            if (!completed.compareAndSet(false, true)) {
                return;
            }
            closing.set(false);
            Toast.makeText(activity, "读取网页配置超时，请再次关闭设置", Toast.LENGTH_SHORT).show();
        }, 5000);
    }

    private void saveAndReload(String userId, Activity activity) {
        if (!ConfigV2.save(userId, true)) {
            Toast.makeText(activity, "配置保存失败", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent restart = new Intent("com.eg.android.AlipayGphone.sesame.restart");
        restart.setPackage(activity.getPackageName());
        restart.putExtra("userId", userId);
        activity.sendBroadcast(restart);
        Toast.makeText(activity, "配置已保存并重新加载", Toast.LENGTH_SHORT).show();
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private static class ModuleAssetWebViewClient extends WebViewClient {
        private final String modulePath;

        ModuleAssetWebViewClient(String modulePath) {
            this.modulePath = modulePath;
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            Uri uri = request.getUrl();
            return !"sesame.local".equals(uri.getHost());
        }

        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            Uri uri = request.getUrl();
            if (!"sesame.local".equals(uri.getHost()) || uri.getPath() == null || !uri.getPath().startsWith("/web/")) {
                return new WebResourceResponse("text/plain", "UTF-8",
                        new ByteArrayInputStream(new byte[0]));
            }
            String entryName = "assets" + uri.getPath();
            try (ZipFile zipFile = new ZipFile(modulePath)) {
                ZipEntry entry = zipFile.getEntry(entryName);
                if (entry == null || entry.isDirectory()) {
                    return null;
                }
                byte[] data = readFully(zipFile.getInputStream(entry));
                return new WebResourceResponse(getMimeType(entryName), "UTF-8", new ByteArrayInputStream(data));
            } catch (Exception e) {
                Log.printStackTrace(TAG, e);
                return null;
            }
        }

        private static byte[] readFully(InputStream input) throws Exception {
            try (InputStream source = input; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = source.read(buffer)) != -1) {
                    output.write(buffer, 0, count);
                }
                return output.toByteArray();
            }
        }

        private static String getMimeType(String path) {
            if (path.endsWith(".html")) return "text/html";
            if (path.endsWith(".js")) return "application/javascript";
            if (path.endsWith(".css")) return "text/css";
            if (path.endsWith(".png")) return "image/png";
            if (path.endsWith(".svg")) return "image/svg+xml";
            return "application/octet-stream";
        }
    }

    private static class SettingsBridge {
        @JavascriptInterface
        public String getTabs() {
            List<ModelDto> tabs = new ArrayList<>();
            for (Map.Entry<String, ModelConfig> entry : ModelTask.getModelConfigMap().entrySet()) {
                ModelConfig config = entry.getValue();
                tabs.add(new ModelDto(entry.getKey(), config.getName(), config.getIcon(), null));
            }
            return JsonUtil.toJsonString(tabs);
        }

        @JavascriptInterface
        public String getModel(String modelCode) {
            ModelConfig modelConfig = ModelTask.getModelConfigMap().get(modelCode);
            if (modelConfig == null) {
                return null;
            }
            List<ModelFieldShowDto> fields = new ArrayList<>();
            for (ModelField<?> field : modelConfig.getFields().values()) {
                fields.add(ModelFieldShowDto.toShowDto(field));
            }
            return JsonUtil.toJsonString(fields);
        }

        @JavascriptInterface
        public String getField(String modelCode, String fieldCode) {
            ModelConfig modelConfig = ModelTask.getModelConfigMap().get(modelCode);
            if (modelConfig == null) {
                return null;
            }
            ModelField<?> field = modelConfig.getModelField(fieldCode);
            return field == null ? null : JsonUtil.toJsonString(ModelFieldInfoDto.toInfoDto(field));
        }

        @JavascriptInterface
        public String setModel(String modelCode, String fieldsValue) {
            ModelConfig modelConfig = ModelTask.getModelConfigMap().get(modelCode);
            if (modelConfig == null) {
                return "FAILED";
            }
            try {
                ModelFields modelFields = modelConfig.getFields();
                Map<String, ModelFieldShowDto> values = JsonUtil.parseObject(
                        fieldsValue, new TypeReference<Map<String, ModelFieldShowDto>>() {});
                for (Map.Entry<String, ModelFieldShowDto> entry : values.entrySet()) {
                    ModelField<?> field = modelFields.get(entry.getKey());
                    if (field != null && entry.getValue() != null) {
                        field.setConfigValue(entry.getValue().getConfigValue());
                    }
                }
                return "SUCCESS";
            } catch (Exception e) {
                Log.printStackTrace(TAG, e);
                return "FAILED";
            }
        }

        @JavascriptInterface
        public void Log(String message) {
        }
    }
}
