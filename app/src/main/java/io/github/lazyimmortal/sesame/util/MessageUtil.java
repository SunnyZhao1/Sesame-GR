package io.github.lazyimmortal.sesame.util;

import org.json.JSONObject;

import io.github.lazyimmortal.sesame.data.ConfigV2;
import io.github.lazyimmortal.sesame.data.ModelField;
import io.github.lazyimmortal.sesame.data.ModelFields;
import io.github.lazyimmortal.sesame.data.modelFieldExt.BooleanModelField;
import io.github.lazyimmortal.sesame.data.modelFieldExt.SelectModelField;
import io.github.lazyimmortal.sesame.util.idMap.UserIdMap;

public class MessageUtil {
    private static final String TAG = MessageUtil.class.getSimpleName();
    private static final String UNKNOWN_TAG = "Unknown TAG";
    public static final String AUTO_BLACKLIST_ON_RISK_FIELD = "autoBlacklistOnRisk";
    public static final String AUTO_BLACKLIST_ON_RISK_NAME = "风控拦截 | 自动拉黑对应任务";
    private static final String[] RISK_CONTROL_KEYWORDS = {
            "访问被拒绝",
            "安全校验",
            "安全验证",
            "风控",
            "风险校验",
            "风险验证",
            "存在风险",
            "请完成验证",
            "滑动验证",
            "验证码",
            "risk_control",
            "security_check"
    };

    public static JSONObject newJSONObject(String str) {
        try {
            return new JSONObject(str);
        } catch (Throwable t) {
            Log.i(TAG, "newJSONObject err:");
            Log.printStackTrace(TAG, t);
        }
        return null;
    }

    public static void printErrorMessage(String tag, JSONObject jo, String errorMessageField) {
        try {
            String errMsg = tag + " error:";
            Log.record(errMsg + jo.getString(errorMessageField));
            Log.i(jo.getString(errorMessageField), jo.toString());
        } catch (Throwable t) {
            Log.i(TAG, "printErrorMessage err:");
            Log.printStackTrace(TAG, t);
        }
    }

    public static Boolean checkMemo(JSONObject jo) {
        return checkMemo(UNKNOWN_TAG, jo);
    }

    public static Boolean checkMemo(String tag, JSONObject jo) {
        try {
            if (!"SUCCESS".equals(jo.optString("memo"))) {
                if (jo.has("memo")) {
                    printErrorMessage(tag, jo, "memo");
                } else {
                    Log.i(tag, jo.toString());
                }
                return false;
            }
            return true;
        } catch (Throwable t) {
            Log.i(TAG, "checkMemo err:");
            Log.printStackTrace(TAG, t);
        }
        return false;
    }

    public static Boolean checkResultCode(JSONObject jo) {
        return checkResultCode(UNKNOWN_TAG, jo);
    }

    public static Boolean checkResultCode(String tag, JSONObject jo) {
        try {
            /// 添加空值检查
            if (jo == null) {
                Log.i(tag, "JSON对象为空");
                return false;
            }

            if (jo.optBoolean("success") && jo.optString("desc").equals("处理成功")) {
                return true;
            }

            Object resultCode = jo.opt("resultCode");
            if (resultCode == null) {
                Log.i(tag, jo.toString());
                return false;
            }
            if (resultCode instanceof Integer) {
                return checkResultCodeInteger(tag, jo);
            } else if (resultCode instanceof String) {
                return checkResultCodeString(tag, jo);
            }
            Log.i(tag, jo.toString());
            return false;
        } catch (Throwable t) {
            Log.i(TAG, "checkResultCode err:");
            Log.printStackTrace(TAG, t);
        }
        return false;
    }

    public static Boolean checkResultCodeString(String tag, JSONObject jo) {
        try {
            String resultCode = jo.optString("resultCode");
            if (!resultCode.equalsIgnoreCase("SUCCESS") && !resultCode.equals("100")) {
                if (jo.has("resultDesc")) {
                    printErrorMessage(tag, jo, "resultDesc");
                } else if (jo.has("resultView")) {
                    printErrorMessage(tag, jo, "resultView");
                } else {
                    Log.i(tag, jo.toString());
                }
                return false;
            }
            return true;
        } catch (Throwable t) {
            Log.i(TAG, "checkResultCodeString err:");
            Log.printStackTrace(TAG, t);
        }
        return false;
    }

    public static Boolean checkResultCodeInteger(String tag, JSONObject jo) {
        try {
            int resultCode = jo.optInt("resultCode");
            if (resultCode != 200) {
                if (jo.has("resultMsg")) {
                    printErrorMessage(tag, jo, "resultMsg");
                } else {
                    Log.i(tag, jo.toString());
                }
                return false;
            }
            return true;
        } catch (Throwable t) {
            Log.i(TAG, "checkResultCodeInteger err:");
            Log.printStackTrace(TAG, t);
        }
        return false;
    }

    public static Boolean checkSuccess(JSONObject jo) {
        return checkSuccess(UNKNOWN_TAG, jo);
    }

    public static Boolean checkSuccess(String tag, JSONObject jo) {
        try {
            if (!jo.optBoolean("success") && !jo.optBoolean("isSuccess")) {
                if (jo.has("errorMsg")) {
                    printErrorMessage(tag, jo, "errorMsg");
                } else if (jo.has("errorMessage")) {
                    printErrorMessage(tag, jo, "errorMessage");
                } else if (jo.has("desc")) {
                    printErrorMessage(tag, jo, "desc");
                } else if (jo.has("resultDesc")) {
                    printErrorMessage(tag, jo, "resultDesc");
                } else if (jo.has("resultView")) {
                    printErrorMessage(tag, jo, "resultView");
                } else {
                    Log.i(tag, jo.toString());
                }
                return false;
            }
            return true;
        } catch (Throwable t) {
            Log.i(TAG, "checkSuccess err:");
            Log.printStackTrace(TAG, t);
        }
        return false;
    }

    public static void checkResultCodeAndMarkTaskBlackList(String listTitle, String taskTitle, JSONObject jo) {
        checkResultCodeAndMarkTaskBlackList(listTitle, taskTitle, jo, true);
    }

    public static void checkRiskAndMarkTaskBlackList(String listTitle, String taskTitle, JSONObject jo) {
        checkResultCodeAndMarkTaskBlackList(listTitle, taskTitle, jo, false);
    }

    private static void checkResultCodeAndMarkTaskBlackList(String listTitle, String taskTitle, JSONObject jo, boolean includeKnownTaskFailures) {
        try {
            if (jo == null) {
                Log.i(listTitle, "JSON对象为空");
                return;
            }
            //标记是否加黑
            boolean canAddBlackList = false;
            boolean riskControlFailure = isRiskControlFailure(jo);

            //共性返回失败关键字
            if (includeKnownTaskFailures && jo.has("desc")) {
                String desc = jo.optString("desc");
                if (desc.contains("不支持rpc调用") || desc.contains("不支持RPC调用")) {
                    canAddBlackList = true;
                }
            }

            //这里根据对应任务返回异常的值精准设置拉黑条件
            switch (listTitle) {
                //蚂蚁森林活力值任务AntForestV2
                case "AntForestVitalityTaskList":
                    markTaskIfNeeded("AntForestV2", listTitle, "蚂蚁森林活力值任务", taskTitle,
                            canAddBlackList, riskControlFailure, jo);
                    break;

                //蚂蚁森林抽抽乐任务AntForestV2
                case "AntForestHuntTaskList":
                    markTaskIfNeeded("AntForestV2", listTitle, "蚂蚁森林抽抽乐任务", taskTitle,
                            canAddBlackList, riskControlFailure, jo);
                    break;

                //庄园饲料任务AntFarm
                case "AntFarmDoFarmTaskList":
                    markTaskIfNeeded("AntFarm", listTitle, "庄园饲料任务", taskTitle,
                            canAddBlackList, riskControlFailure, jo);
                    break;

                //庄园装扮抽抽乐任务AntFarm
                case "AntFarmDrawMachineTaskList":
                    markTaskIfNeeded("AntFarm", listTitle, "庄园装扮抽抽乐任务", taskTitle,
                            canAddBlackList, riskControlFailure, jo);
                    break;

                //神奇物种任务AntDodo
                case "AntDodoTaskList":
                    markTaskIfNeeded("AntDodo", listTitle, "神奇物种任务", taskTitle,
                            canAddBlackList, riskControlFailure, jo);
                    break;

                //神奇海洋普通任务AntOcean
                case "AntOceanAntiepTaskList":
                    markTaskIfNeeded("AntOcean", listTitle, "神奇海洋普通任务", taskTitle,
                            canAddBlackList, riskControlFailure, jo);
                    break;

                //神奇海洋去摸鱼任务AntOcean
                case "AntOceanFishBlackList":
                    markTaskIfNeeded("AntOcean", listTitle, "神奇海洋去摸鱼任务", taskTitle,
                            canAddBlackList, riskControlFailure, jo);
                    break;

                //农场肥料任务AntOrchard
                case "AntOrchardTaskList":
                    if (includeKnownTaskFailures && jo.has("desc")) {
                        String desc = jo.optString("desc");
                        if (desc.contains("任务全局配置不存在")) {
                            canAddBlackList = true;
                        }
                    }
                    markTaskIfNeeded("AntOrchard", listTitle, "农场肥料任务", taskTitle,
                            canAddBlackList, riskControlFailure, jo);
                    break;

                //新村任务AntStall
                case "AntStallTaskList":
                    markTaskIfNeeded("AntStall", listTitle, "新村任务", taskTitle,
                            canAddBlackList, riskControlFailure, jo);
                    break;

                //运动任务AntSports
                case "AntSportsTaskList":
                    if (includeKnownTaskFailures && jo.has("errorCode")) {
                        String errorCode = jo.optString("errorCode");
                        // {"ariverRpcTraceId":"21a4804717677001946607240e1734","errorCode":"TASK_ID_INVALID","errorMsg":"海豚任务id非法","retryable":false,"success":false}
                        if (errorCode.contains("TASK_ID_INVALID")) {
                            canAddBlackList = true;
                        }

                    }
                    if (includeKnownTaskFailures && jo.has("errorMsg")) {
                        String errorMsg = jo.optString("errorMsg");
                        if (errorMsg.contains("海豚活动触发不可重试错误")) {
                            canAddBlackList = true;
                        }
                    }
                    markTaskIfNeeded("AntSports", listTitle, "运动任务", taskTitle,
                            canAddBlackList, riskControlFailure, jo);
                    break;

                //会员任务AntMember
                case "AntMemberTaskList":
                    markTaskIfNeeded("AntMember", listTitle, "会员任务", taskTitle,
                            canAddBlackList, riskControlFailure, jo);
                    break;

                //会员芝麻信用任务芝麻粒AntMember
                case "MemberCreditSesameTaskList":
                    if (includeKnownTaskFailures && jo.has("resultView")) {
                        String resultView = jo.optString("resultView");
                        if (resultView.contains("不是有效的入参") || resultView.contains("存在进行中的生活记录")|| resultView.contains("生活记录模板不存在")) {
                            canAddBlackList = true;
                        }
                    }
                    markTaskIfNeeded("AntMember", listTitle, "会员芝麻信用任务芝麻粒", taskTitle,
                            canAddBlackList, riskControlFailure, jo);
                    break;

            }
        } catch (Throwable t) {
            Log.i(TAG, "checkSuccess err:");
            Log.printStackTrace(TAG, t);
        }
    }

    private static boolean isRiskControlFailure(JSONObject jo) {
        String response = jo.toString().toLowerCase(java.util.Locale.ROOT);
        String resultCode = jo.optString("resultCode");
        boolean failedResultCode = !StringUtil.isEmpty(resultCode)
                && !"SUCCESS".equalsIgnoreCase(resultCode)
                && !"100".equals(resultCode)
                && !"200".equals(resultCode);
        boolean explicitFailure = response.contains("\"success\":false")
                || response.contains("\"issuccess\":false")
                || response.contains("\"resultcode\":\"fail")
                || response.contains("\"resultcode\":\"error")
                || failedResultCode
                || (!StringUtil.isEmpty(jo.optString("errorCode"))
                && !"SUCCESS".equalsIgnoreCase(jo.optString("errorCode")));
        boolean explicitSuccess = jo.optBoolean("success")
                || jo.optBoolean("isSuccess")
                || "SUCCESS".equalsIgnoreCase(resultCode)
                || "100".equals(resultCode)
                || "200".equals(resultCode);
        if (explicitSuccess && !explicitFailure) {
            return false;
        }
        for (String keyword : RISK_CONTROL_KEYWORDS) {
            if (response.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private static boolean canAutoBlacklistOnRisk(String modelCode, boolean riskControlFailure) {
        if (!riskControlFailure) {
            return false;
        }
        ModelFields modelFields = ConfigV2.INSTANCE.getModelFieldsMap().get(modelCode);
        if (modelFields == null) {
            return false;
        }
        ModelField<?> field = modelFields.get(AUTO_BLACKLIST_ON_RISK_FIELD);
        return field instanceof BooleanModelField && Boolean.TRUE.equals(field.getValue());
    }

    private static void markTaskIfNeeded(String modelCode, String listTitle, String taskListName,
                                         String taskTitle, boolean knownTaskFailure,
                                         boolean riskControlFailure, JSONObject response) {
        boolean autoBlacklist = canAutoBlacklistOnRisk(modelCode, riskControlFailure);
        if (riskControlFailure) {
            String account = UserIdMap.getShowName(UserIdMap.getCurrentUid());
            String reason = getRiskReason(response);
            String action;
            if (!autoBlacklist && !knownTaskFailure) {
                action = "未自动关闭：该模块的风控自动拉黑开关未开启";
            } else {
                action = MarkTaskBlackList(modelCode, listTitle, taskListName, taskTitle)
                        ? (autoBlacklist
                                ? "已自动关闭对应任务并保存配置"
                                : "已按既有异常规则关闭对应任务并保存配置")
                        : "自动关闭对应任务失败";
            }
            Log.risk("风控拦截🚨账号[" + account + "]功能[" + taskListName + "]任务[" + taskTitle
                    + "]原因[" + reason + "]处置[" + action + "]");
            return;
        }
        if (knownTaskFailure) {
            MarkTaskBlackList(modelCode, listTitle, taskListName, taskTitle);
        }
    }

    private static String getRiskReason(JSONObject response) {
        String[] fields = {"errorMsg", "errorMessage", "desc", "resultDesc", "resultView", "memo", "resultCode"};
        for (String field : fields) {
            String value = response.optString(field);
            if (!StringUtil.isEmpty(value)) {
                return value.length() > 300 ? value.substring(0, 300) : value;
            }
        }
        return "响应包含风控关键字";
    }

    public static synchronized boolean handleRpcRiskFailure(String method, String requestSource,
                                                            String responseString) {
        try {
            JSONObject response;
            try {
                response = new JSONObject(responseString);
            } catch (Exception parseError) {
                if (!containsRiskKeyword(responseString)) {
                    return false;
                }
                response = new JSONObject();
                response.put("errorMessage", responseString.length() > 300
                        ? responseString.substring(0, 300) : responseString);
            }
            if (!isRiskControlFailure(response)) {
                return false;
            }
            String modelCode;
            String featureName;
            String[] fieldCodes;
            if ("alipay.mobile.ipsponsorprod.consume.gold.task.signin.calendar".equals(method)) {
                if (requestSource != null && requestSource.contains(".consumeGold.")) {
                    modelCode = "ConsumeGold";
                    featureName = "消费金模块";
                    fieldCodes = new String[]{"enable"};
                } else if (requestSource != null && requestSource.contains(".antMember.")) {
                    modelCode = "AntMember";
                    featureName = "消费金签到";
                    fieldCodes = new String[]{"signinCalendar"};
                } else {
                    logMappedRpcRisk(method, "消费金签到", response,
                            "已关联到消费金签到接口，但无法确认由独立消费金模块还是会员功能发起，未自动关闭");
                    return true;
                }
            } else if ("alipay.mrchservbase.mrchbusiness.sign.transcode.check".equals(method)) {
                modelCode = "AntMember";
                featureName = "商家服务签到/开门打卡";
                fieldCodes = new String[]{"merchantSignIn", "merchantKMDK"};
            } else {
                return false;
            }

            ModelFields modelFields = ConfigV2.INSTANCE.getModelFieldsMap().get(modelCode);
            boolean autoDisable = canAutoBlacklistOnRisk(modelCode, true);
            String action;
            if (modelFields == null) {
                action = "关联功能配置不存在，未自动关闭";
            } else if (!autoDisable) {
                action = "已关联具体功能；该模块的风控自动拉黑开关未开启";
            } else {
                StringBuilder disabledNames = new StringBuilder();
                for (String fieldCode : fieldCodes) {
                    ModelField<?> field = modelFields.get(fieldCode);
                    if (field instanceof BooleanModelField && Boolean.TRUE.equals(field.getValue())) {
                        field.setObjectValue(false);
                        if (disabledNames.length() > 0) {
                            disabledNames.append("、");
                        }
                        disabledNames.append(field.getName());
                    }
                }

                if (disabledNames.length() == 0) {
                    action = "对应功能原本已关闭";
                } else if (ConfigV2.save(UserIdMap.getCurrentUid(), false)) {
                    action = "已自动关闭[" + disabledNames + "]并保存配置";
                } else {
                    action = "关闭[" + disabledNames + "]后保存配置失败";
                }
            }
            logMappedRpcRisk(method, featureName, response, action);
            return true;
        } catch (Throwable t) {
            Log.printStackTrace(TAG, t);
            return false;
        }
    }

    private static boolean containsRiskKeyword(String response) {
        if (StringUtil.isEmpty(response)) {
            return false;
        }
        String lowerResponse = response.toLowerCase(java.util.Locale.ROOT);
        for (String keyword : RISK_CONTROL_KEYWORDS) {
            if (lowerResponse.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private static void logMappedRpcRisk(String method, String featureName,
                                         JSONObject response, String action) {
        String account = UserIdMap.getShowName(UserIdMap.getCurrentUid());
        Log.risk("风控拦截🚨账号[" + account + "]功能[" + featureName + "]接口[" + method
                + "]原因[" + getRiskReason(response) + "]处置[" + action + "]");
    }

    public static synchronized boolean MarkTaskBlackList(String ModelFieldsType, String listTitle, String TaskListName, String taskTitle) {
        if (StringUtil.isEmpty(taskTitle)) {
            Log.record("添加" + TaskListName + "黑名单失败：任务名称为空");
            return false;
        }
        ConfigV2 config = ConfigV2.INSTANCE;
        ModelFields TaskModelFields = config.getModelFieldsMap().get(ModelFieldsType);
        if (TaskModelFields == null) {
            Log.record("添加" + TaskListName + "黑名单失败：" + taskTitle);
            return false;
        }
        ModelField<?> taskField = TaskModelFields.get(listTitle);
        if (!(taskField instanceof SelectModelField)) {
            Log.record("添加" + TaskListName + "黑名单失败：" + taskTitle);
            return false;
        }
        SelectModelField TaskSelectModelField = (SelectModelField) taskField;
        if (!TaskSelectModelField.contains(taskTitle)) {
            TaskSelectModelField.add(taskTitle, 0); // 数组类型忽略count，传0
        }
        if (ConfigV2.save(UserIdMap.getCurrentUid(), false)) {
            Log.record("自动拉黑🏴在[" + TaskListName + "]中添加[" + taskTitle + "]黑名单:" + TaskSelectModelField.getValue());
            return true;
        } else {
            Log.record("添加" + TaskListName + "黑名单失败：" + taskTitle);
            return false;
        }
    }

}
