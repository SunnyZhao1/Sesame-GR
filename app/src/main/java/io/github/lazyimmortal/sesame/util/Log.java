package io.github.lazyimmortal.sesame.util;

import com.elvishew.xlog.LogLevel;
import com.elvishew.xlog.Logger;
import com.elvishew.xlog.XLog;
import com.elvishew.xlog.flattener.PatternFlattener;
import com.elvishew.xlog.printer.file.FilePrinter;
import com.elvishew.xlog.printer.file.backup.NeverBackupStrategy;
import com.elvishew.xlog.printer.file.clean.NeverCleanStrategy;
import com.elvishew.xlog.printer.file.naming.FileNameGenerator;
import io.github.lazyimmortal.sesame.model.normal.base.BaseModel;
import io.github.lazyimmortal.sesame.util.idMap.UserIdMap;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class Log {

    static {
        XLog.init(LogLevel.ALL);
    }

    public static final ThreadLocal<SimpleDateFormat> DATE_FORMAT_THREAD_LOCAL = new ThreadLocal<SimpleDateFormat>() {

        @Override
        protected SimpleDateFormat initialValue() {
            return new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        }

    };

    public static final ThreadLocal<SimpleDateFormat> DATE_TIME_FORMAT_THREAD_LOCAL = new ThreadLocal<SimpleDateFormat>() {

        @Override
        protected SimpleDateFormat initialValue() {
            return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
        }

    };

    public static final ThreadLocal<SimpleDateFormat> OTHER_DATE_TIME_FORMAT_THREAD_LOCAL = new ThreadLocal<SimpleDateFormat>() {

        @Override
        protected SimpleDateFormat initialValue() {
            return new SimpleDateFormat("yyyy.MM.dd HH:mm:ss", Locale.getDefault());
        }

    };

    private static final Logger runtimeLogger = XLog.tag("RUNTIME").printers(
            new FilePrinter.Builder(FileUtil.LOG_DIRECTORY_FILE.getPath())
                    .fileNameGenerator(new CustomDateFileNameGenerator("runtime"))
                    .backupStrategy(new NeverBackupStrategy())
                    .cleanStrategy(new NeverCleanStrategy())
                    .flattener(new PatternFlattener("{d HH:mm:ss.SSS} {t}: {m}"))
                    .build()).build();

    private static final Logger recordLogger = XLog.tag("RECORD").printers(
            new FilePrinter.Builder(FileUtil.LOG_DIRECTORY_FILE.getPath())
                    .fileNameGenerator(new CustomDateFileNameGenerator("record"))
                    .backupStrategy(new NeverBackupStrategy())
                    .cleanStrategy(new NeverCleanStrategy())
                    .flattener(new PatternFlattener("{d HH:mm:ss.SSS} {m}"))
                    .build()).build();

    private static final Logger systemLogger = XLog.tag("SYSTEM").printers(
            new FilePrinter.Builder(FileUtil.LOG_DIRECTORY_FILE.getPath())
                    .fileNameGenerator(new CustomDateFileNameGenerator("system"))
                    .backupStrategy(new NeverBackupStrategy())
                    .cleanStrategy(new NeverCleanStrategy())
                    .flattener(new PatternFlattener("{d HH:mm:ss.SSS} {t}: {m}"))
                    .build()).build();

    private static final Logger debugLogger = XLog.tag("DEBUG").printers(
            new FilePrinter.Builder(FileUtil.LOG_DIRECTORY_FILE.getPath())
                    .fileNameGenerator(new CustomDateFileNameGenerator("debug"))
                    .backupStrategy(new NeverBackupStrategy())
                    .cleanStrategy(new NeverCleanStrategy())
                    .flattener(new PatternFlattener("{d HH:mm:ss.SSS} {t}: {m}"))
                    .build()).build();

    private static final Logger forestLogger = XLog.tag("FOREST").printers(
            new FilePrinter.Builder(FileUtil.LOG_DIRECTORY_FILE.getPath())
                    .fileNameGenerator(new CustomDateFileNameGenerator("forest"))
                    .backupStrategy(new NeverBackupStrategy())
                    .cleanStrategy(new NeverCleanStrategy())
                    .flattener(new PatternFlattener("{d HH:mm:ss.SSS} {m}"))
                    .build()).build();

    private static final Logger farmLogger = XLog.tag("FARM").printers(
            new FilePrinter.Builder(FileUtil.LOG_DIRECTORY_FILE.getPath())
                    .fileNameGenerator(new CustomDateFileNameGenerator("farm"))
                    .backupStrategy(new NeverBackupStrategy())
                    .cleanStrategy(new NeverCleanStrategy())
                    .flattener(new PatternFlattener("{d HH:mm:ss.SSS} {m}"))
                    .build()).build();

    private static final Logger otherLogger = XLog.tag("OTHER").printers(
            new FilePrinter.Builder(FileUtil.LOG_DIRECTORY_FILE.getPath())
                    .fileNameGenerator(new CustomDateFileNameGenerator("other"))
                    .backupStrategy(new NeverBackupStrategy())
                    .cleanStrategy(new NeverCleanStrategy())
                    .flattener(new PatternFlattener("{d HH:mm:ss.SSS} {m}"))
                    .build()).build();

    private static final Logger errorLogger = XLog.tag("ERROR").printers(
            new FilePrinter.Builder(FileUtil.LOG_DIRECTORY_FILE.getPath())
                    .fileNameGenerator(new CustomDateFileNameGenerator("error"))
                    .backupStrategy(new NeverBackupStrategy())
                    .cleanStrategy(new NeverCleanStrategy())
                    .flattener(new PatternFlattener("{d HH:mm:ss.SSS} {t}: {m}"))
                    .build()).build();

    private static final Logger riskLogger = XLog.tag("RISK").printers(
            new FilePrinter.Builder(FileUtil.LOG_DIRECTORY_FILE.getPath())
                    .fileNameGenerator(new CustomDateFileNameGenerator("risk"))
                    .backupStrategy(new NeverBackupStrategy())
                    .cleanStrategy(new NeverCleanStrategy())
                    .flattener(new PatternFlattener("{d HH:mm:ss.SSS} {m}"))
                    .build()).build();

    private static final Map<String, Logger> accountLoggers = new ConcurrentHashMap<>();
    private static final String[] RISK_ERROR_KEYWORDS = {
            "访问被拒绝", "安全校验", "安全验证", "风控", "风险校验",
            "风险验证", "存在风险", "请完成验证", "滑动验证", "验证码",
            "risk_control", "security_check"
    };

    public static void i(String s) {
        runtimeLogger.i(s);
    }

    public static void i(String tag, String s) {
        i(tag + ", " + s);
    }

    public static void record(String str) {
        runtimeLogger.i(str);
        if (!BaseModel.getRecordLog().getValue()) {
            return;
        }
        recordLogger.i(str);
        getAccountLogger("record").i(str);
    }

    public static void system(String tag, String s) {
        systemLogger.i(tag + ", " + s);
    }

    public static void debug(String s) {
        debugLogger.d(s);
    }

    public static void forest(String s) {
        record(s);
        forestLogger.i(s);
        getAccountLogger("forest").i(s);
    }

    public static void farm(String s) {
        record(s);
        farmLogger.i(s);
        getAccountLogger("farm").i(s);
    }

    public static void other(String s) {
        record(s);
        otherLogger.i(s);
        getAccountLogger("other").i(s);
    }

    public static void risk(String s) {
        riskLogger.i(s);
        getAccountLogger("risk").i(s);
        runtimeLogger.i(s);
    }

    public static void error(String s) {
        error(s, true);
    }

    public static void errorWithoutRiskMirror(String s) {
        error(s, false);
    }

    private static void error(String s, boolean mirrorRisk) {
        errorLogger.i(s);
        i(s);
        if (mirrorRisk) {
            mirrorRiskError(s);
        }
    }

    public static void printStackTrace(Throwable t) {
        String str = android.util.Log.getStackTraceString(t);
        errorLogger.i(str);
        i(str);
        mirrorRiskError(str);
    }

    public static void printStackTrace(String tag, Throwable t) {
        String str = tag + ", " + android.util.Log.getStackTraceString(t);
        errorLogger.i(str);
        i(str);
        mirrorRiskError(str);
    }

    private static void mirrorRiskError(String error) {
        if (StringUtil.isEmpty(error)) {
            return;
        }
        String lowerError = error.toLowerCase(Locale.ROOT);
        boolean risk = false;
        for (String keyword : RISK_ERROR_KEYWORDS) {
            if (lowerError.contains(keyword)) {
                risk = true;
                break;
            }
        }
        if (!risk) {
            return;
        }
        String summary = error.replace('\r', ' ').replace('\n', ' ').trim();
        if (summary.length() > 500) {
            summary = summary.substring(0, 500);
        }
        String account = UserIdMap.getShowName(UserIdMap.getCurrentUid());
        riskLogger.i("风控异常🚨账号[" + account + "]来源[错误日志兜底]原因[" + summary
                + "]处置[未关联到具体任务，未自动关闭任务]");
        getAccountLogger("risk").i("风控异常🚨账号[" + account + "]来源[错误日志兜底]原因["
                + summary + "]处置[未关联到具体任务，未自动关闭任务]");
    }

    public static String getLogFileName(String logName) {
        SimpleDateFormat sdf = DATE_FORMAT_THREAD_LOCAL.get();
        if (sdf == null) {
            sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        }
        return logName + "." + sdf.format(new Date()) + ".log";
    }

    private static Logger getAccountLogger(String logName) {
        String userId = UserIdMap.getCurrentUid();
        if (StringUtil.isEmpty(userId)) {
            userId = "default";
        }
        String loggerKey = userId + ":" + logName;
        final String accountId = userId;
        return accountLoggers.computeIfAbsent(loggerKey, key ->
                XLog.tag(logName.toUpperCase(Locale.ROOT)).printers(
                        new FilePrinter.Builder(FileUtil.getAccountLogDirectoryFile(accountId).getPath())
                                .fileNameGenerator(new CustomDateFileNameGenerator(logName))
                                .backupStrategy(new NeverBackupStrategy())
                                .cleanStrategy(new NeverCleanStrategy())
                                .flattener(new PatternFlattener("{d HH:mm:ss.SSS} {m}"))
                                .build()).build());
    }

    public static String getFormatDateTime() {
        SimpleDateFormat simpleDateFormat = DATE_TIME_FORMAT_THREAD_LOCAL.get();
        if (simpleDateFormat == null) {
            simpleDateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
        }
        return simpleDateFormat.format(new Date());
    }

    public static String getFormatDate() {
        return getFormatDateTime().split(" ")[0];
    }

    public static String getFormatTime() {
        return getFormatDateTime().split(" ")[1];
    }

    /* //日期转换为时间戳 */
    public static long timeToStamp(String timers) {
        Date d = new Date();
        long timeStamp;
        try {
            SimpleDateFormat simpleDateFormat = OTHER_DATE_TIME_FORMAT_THREAD_LOCAL.get();
            if (simpleDateFormat == null) {
                simpleDateFormat = new SimpleDateFormat("yyyy.MM.dd HH:mm:ss", Locale.getDefault());
            }
            Date newD = simpleDateFormat.parse(timers);
            if (newD != null) {
                d = newD;
            }
        } catch (ParseException ignored) {
        }
        timeStamp = d.getTime();
        return timeStamp;
    }

    public static class CustomDateFileNameGenerator implements FileNameGenerator {

        ThreadLocal<SimpleDateFormat> mLocalDateFormat = new ThreadLocal<SimpleDateFormat>() {

            @Override
            protected SimpleDateFormat initialValue() {
                return new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            }

        };

        private final String name;

        public CustomDateFileNameGenerator(String name) {
            this.name = name;
        }

        @Override
        public boolean isFileNameChangeable() {
            return true;
        }

        /**
         * Generate a file name which represent a specific date.
         */
        @Override
        public String generateFileName(int logLevel, long timestamp) {
            SimpleDateFormat sdf = mLocalDateFormat.get();
            if (sdf == null) {
                sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            }
            return name + "." + sdf.format(new Date(timestamp)) + ".log";
        }
    }

}
