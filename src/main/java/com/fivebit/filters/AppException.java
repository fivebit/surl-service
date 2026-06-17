package com.fivebit.filters;

import com.fivebit.utils.Constants;

/**
 * 业务异常类
 *
 * 包含业务级别的错误状态码、错误码标识和错误数据。
 * 由 GlobalExceptionHandler 统一捕获并返回 JSON 错误响应。
 */
public class AppException extends Exception {
    private int status = Constants.APP_ERROR_STATUS;

    /** 业务错误码 */
    private String code;

    /** 错误数据 */
    private Object data;

    public AppException(Integer status, String code, Object data) {
        super((String) data);
        this.code = code;
        this.data = data;
    }

    public AppException(String code, Object data) {
        super((String) data);
        this.code = code;
        this.data = data;
    }

    public AppException(String code) {
        super((String) "");
        this.code = code;
    }

    public int getStatus() {
        return status;
    }

    public void setStatus(int status) {
        this.status = status;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public Object getData() {
        return data;
    }

    public void setData(Object data) {
        this.data = data;
    }
}
