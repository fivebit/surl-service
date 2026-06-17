package com.fivebit.filters;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.fivebit.components.Slog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseBody;

import javax.servlet.http.HttpServletRequest;

/**
 * Created by fivebit on 2017/6/30.
 */
@ControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(value = AppException.class)
    @ResponseBody
    public JSONObject jsonErrorHandler(HttpServletRequest req, AppException e) throws Exception {
        log.warn("AppException uri:{} status:{} code:{} data:{}", req.getRequestURI(), e.getStatus(), e.getCode(), e.getData());
        JSONObject ret = new JSONObject();
        ret.put("status",e.getStatus());
        ret.put("code",e.getCode());
        ret.put("data",e.getData());
        return ret;
    }

    @ExceptionHandler(value = Exception.class)
    @ResponseBody
    public JSONObject unknownErrorHandler(HttpServletRequest req, Exception e) throws Exception {
        log.error("Unhandled exception uri:{} msg:{}", req.getRequestURI(), e.getMessage(), e);
        JSONObject ret = new JSONObject();
        ret.put("status",500);
        ret.put("code","-1");
        ret.put("data","internal error");
        return ret;
    }
}
