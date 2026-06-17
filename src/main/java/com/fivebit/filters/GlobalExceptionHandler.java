package com.fivebit.filters;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseBody;

import javax.servlet.http.HttpServletRequest;
import java.util.logging.Logger;

/**
 * 全局异常处理器
 *
 * 统一捕获 AppException 并返回 JSON 格式的错误响应，避免暴露堆栈信息。
 * 响应格式：{status, code, data}
 */
@ControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = Logger.getLogger(GlobalExceptionHandler.class.getName());

    @ExceptionHandler(value = AppException.class)
    @ResponseBody
    public JSONObject jsonErrorHandler(HttpServletRequest req, AppException e) throws Exception {
        log.warning("AppException caught: " + e.getCode() + " " + e.getData()
                + " from " + req.getMethod() + " " + req.getRequestURI());
        JSONObject ret = new JSONObject();
        ret.put("status", e.getStatus());
        ret.put("code", e.getCode());
        ret.put("data", e.getData());
        return ret;
    }
}
