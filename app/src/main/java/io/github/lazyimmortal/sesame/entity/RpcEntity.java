package io.github.lazyimmortal.sesame.entity;

import lombok.Getter;

@Getter
public class RpcEntity {

    private final Thread requestThread;

    private final String requestMethod;

    private final String requestData;

    private final String requestRelation;

    private final String requestSource;

    //private final Long requestTime;

    private volatile Boolean hasResult = false;

    private volatile Boolean hasError = false;

    private volatile Object responseObject;

    private volatile String responseString;

    public RpcEntity() {
        this(null, null);
    }

    public RpcEntity(String requestMethod, String requestData) {
        this(requestMethod, requestData, null);
    }

    /*public RpcEntity(String requestMethod, String requestData, String requestRelation) {
        this(requestMethod, requestData, requestRelation, null);
    }*/

    public RpcEntity(String requestMethod, String requestData, String requestRelation) {
        this.requestThread = Thread.currentThread();
        this.requestMethod = requestMethod;
        this.requestData = requestData;
        this.requestRelation = requestRelation;
        this.requestSource = findRequestSource();
        //this.requestTime = requestTime;
    }

    private static String findRequestSource() {
        for (StackTraceElement element : Thread.currentThread().getStackTrace()) {
            String className = element.getClassName();
            if (className.startsWith("io.github.lazyimmortal.sesame.model.task.")
                    && (className.endsWith("RpcCall") || className.endsWith("Service"))) {
                return className;
            }
        }
        return null;
    }

    public void setResponseObject(Object result, String resultStr) {
        this.hasResult = true;
        this.responseObject = result;
        this.responseString = resultStr;
    }

    public void setError() {
        this.hasError = true;
    }
}
