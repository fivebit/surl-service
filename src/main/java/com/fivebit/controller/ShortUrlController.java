package com.fivebit.controller;

import com.fivebit.components.Slog;
import com.fivebit.filters.AppException;
import com.fivebit.service.ShortUrlService;
import com.fivebit.utils.Constants;
import com.fivebit.utils.Utils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.Map;

/**
 * 短链接服务 REST API 控制器
 *
 * 核心端点：
 * <ul>
 *   <li>GET /s/{code} — 跳转：将短码 302 重定向到原始 URL</li>
 *   <li>GET /s/gen   — 生成：批量生成长 URL 对应的短链接（最多 50 个）</li>
 *   <li>GET /s/times/{code} — 查询短码点击次数</li>
 * </ul>
 */
@RestController
@RequestMapping(value = "/s", produces = {MediaType.APPLICATION_JSON_VALUE})
public class ShortUrlController {
    @Autowired
    private Slog slog;
    @Autowired
    private ShortUrlService shortUrlService;

    /**
     * 短链跳转 — 根据短码获取原始 URL 并发起 302 重定向
     *
     * 流程：
     * 1. 校验短码格式（非空且不超过 6 位）
     * 2. 从 ShortUrlService 获取原始 URL（Redis 优先，DB 兜底）
     * 3. 异步更新点击计数（frequency +1）
     * 4. 302 重定向到原始 URL
     *
     * @param code 6 位 62 进制短码
     * @return 302 FOUND（Location 头部指向原始 URL），未找到返回 JSON 错误
     */
    @GetMapping("/{code}")
    public ResponseEntity redirectShortUrl(@PathVariable("code") String code) throws AppException {
        slog.info("redirectShortUrl begin:" + code);
        if (Utils.checkString(code, Constants.CODE_LENGTH_MAX) == false) {
            slog.warn("redirectShortUrl code format invalid:" + code);
            throw new AppException("0", "code format error");
        }
        String org_url = shortUrlService.getOrgUrlByCode(code);
        if (org_url == null) {
            slog.warn("redirectShortUrl code not found in redis/db:" + code);
            throw new AppException("0", "cant find surl-service by:" + code);
        }
        slog.info("redirectShortUrl success:" + code + " -> " + org_url);
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(org_url)).build();
    }

    @PostMapping("")
    public ResponseEntity createShortUrl() {
        // POST 方式预留，暂未实现
        return null;
    }

    /**
     * 批量生成短链接
     *
     * 流程：
     * 1. 校验 access_token
     * 2. 遍历 URL 列表，对每个 URL：
     *    a. 检查 URL 格式是否合法
     *    b. 查询 Redis 去重缓存（一天内相同的 URL 返回相同短码）
     *    c. Redis INCR 获取唯一 ID → 62 进制编码
     *    d. 写入 Redis（短码→URL，URL→短码）
     * 3. 异步批量写入 PostgreSQL
     *
     * @param access_token 鉴权令牌（当前硬编码）
     * @param urls_long    原始长 URL 列表，最多 50 个
     * @return JSON 响应
     */
    @GetMapping("/gen")
    public ResponseEntity createShortUrlByGet(@RequestParam(value = "access_token", required = true) String access_token,
                                              @RequestParam(value = "url_long") List<String> urls_long ) throws AppException {
        slog.info("createShortUrlByGet ak:" + access_token + " urls count:" + urls_long.size());
        if (access_token.equals(Constants.ACCESS_TOKEN) == false) {
            slog.warn("createShortUrlByGet auth failed, ak:" + access_token);
            throw new AppException("0", "NO AUTH");
        }
        List<Map<String, String>> short_urls = shortUrlService.makeShortUrl(urls_long);
        slog.info("createShortUrlByGet end, generated:" + short_urls.size() + " urls");
        return ResponseEntity.ok(Utils.getRespons(short_urls));
    }

    /**
     * 查询短码点击次数
     *
     * @param code 6 位短码
     * @return JSON {status, code, data: count}
     */
    @GetMapping("times/{code}")
    public ResponseEntity getClickTimes(@PathVariable("code") String code) throws AppException {
        slog.info("getClickTimes code:" + code);
        return ResponseEntity.ok(Utils.getRespons(shortUrlService.getClickTimes(code)));
    }
}
