package com.fivebit.filters;

import org.slf4j.MDC;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import javax.servlet.*;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;

/**
 * 请求跟踪过滤器：为每个请求分配 trace ID 并记录请求/响应摘要。
 */
@Component
@Order(1)
public class RequestTraceFilter implements Filter {

    private static final String TRACE_HEADER = "X-Request-ID";
    private static final String TRACE_MDC_KEY = "traceId";

    @Override
    public void doFilter(ServletRequest request, ServletResponse response,
                         FilterChain chain) throws IOException, ServletException {

        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;

        // 优先使用客户端传入的 trace ID，否则自动生成
        String traceId = req.getHeader(TRACE_HEADER);
        if (traceId == null || traceId.isEmpty()) {
            traceId = UUID.randomUUID().toString().replace("-", "").substring(0, 15);
        }

        MDC.put(TRACE_MDC_KEY, traceId);
        resp.setHeader(TRACE_HEADER, traceId);

        long start = System.currentTimeMillis();
        try {
            chain.doFilter(request, response);
        } finally {
            long cost = System.currentTimeMillis() - start;
            // 访问日志
            String uri = req.getRequestURI();
            String method = req.getMethod();
            int status = resp.getStatus();
            System.out.printf("[ACCESS] %s %s %d %dms trace=%s%n",
                    method, uri, status, cost, traceId);
            MDC.remove(TRACE_MDC_KEY);
        }
    }
}
