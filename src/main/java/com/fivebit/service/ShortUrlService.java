package com.fivebit.service;

import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.fivebit.components.Slog;
import com.fivebit.components.Sredis;
import com.fivebit.dao.UrlsDao;
import com.fivebit.entity.UrlsEntity;
import com.fivebit.filters.AppException;
import com.fivebit.tasks.TaskService;
import com.fivebit.utils.Constants;
import com.fivebit.utils.Utils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URLDecoder;
import java.util.List;
import java.util.Map;

/**
 * 短链接核心业务逻辑
 *
 * 包含两大核心流程：
 * <ul>
 *   <li>getOrgUrlByCode — 短码跳转：Redis 优先查询，DB 兜底，异步更新计数</li>
 *   <li>makeShortUrl — 短码生成：Redis 去重 → INCR 发号 → 62 进制编码 → 双写 Redis + 异步落库</li>
 * </ul>
 */
@Service
public class ShortUrlService {
    @Autowired
    Slog slog;
    @Autowired
    Sredis sredis;
    @Autowired
    UrlsDao urlsDao;

    @Autowired
    TaskService taskService;

    @Value("${shorturl.incrkey}")
    String short_url_index;
    @Value("${shorturl.http_prefix}")
    String http_prefix;

    /**
     * 根据短码获取原始 URL（Redis 优先，DB 兜底）
     *
     * 流程：
     * 1. 从 Redis 查询（key = 短码，TTL 10 天）
     * 2. 命中 → 直接返回并异步更新计数
     * 3. 未命中 → 查 PostgreSQL → 写回 Redis（缓存预热）
     * 4. 异步将 status 更新为 'click'，frequency +1
     *
     * @param code 6 位短码
     * @return 原始 URL，未找到返回 null
     */
    public String getOrgUrlByCode(String code) {
        // 1. Redis 查询（缓存层，减少 DB 压力）
        String org_url = sredis.getString(code);
        if (org_url == null) {
            // 2. Redis 未命中 → DB 兜底查询
            slog.info("getOrgUrlByCode redis miss, query db for code:" + code);
            UrlsEntity urlsEntity = urlsDao.getUrlInfoByCode(code);
            if (urlsEntity != null) {
                org_url = urlsEntity.getOrgUrl();
            } else {
                slog.warn("getOrgUrlByCode code not found in db either:" + code);
            }
        } else {
            slog.info("getOrgUrlByCode redis hit, code:" + code);
        }
        final String long_url = org_url;
        // 3. 异步更新：回写 Redis + 更新 DB 状态和点击计数
        taskService.submit(() -> {
            updateShortUrlInfo(code, long_url);
            return 0;
        });
        return org_url;
    }

    /**
     * 批量生成短链接（核心发号器逻辑）
     *
     * 流程：
     * 1. 校验批量数量上限（≤ 50）
     * 2. 遍历每个 URL：
     *    a. URL 解码 + 格式校验
     *    b. Redis 去重查询（一天内相同 URL 复用短码）
     *    c. Redis INCR 获取全局唯一 ID
     *    d. Long → 62 进制编码（6 位短码）
     *    e. 写入 Redis：短码→URL（TTL 10天）+ URL→短码（TTL 1天）
     * 3. 异步批量写入 PostgreSQL（UPSERT）
     *
     * @param urls_long 原始长 URL 列表
     * @return 每个元素包含 url_short / url_long / type / result
     */
    public List<Map<String, String>> makeShortUrl(List<String> urls_long) throws AppException {
        if (urls_long.size() > Constants.ENCODE_URL_BATCH_MAX) {
            slog.warn("makeShortUrl batch too large:" + urls_long.size() + " max:" + Constants.ENCODE_URL_BATCH_MAX);
            throw new AppException("0", "url list must less:" + Constants.ENCODE_URL_BATCH_MAX);
        }
        slog.info("makeShortUrl origin urls_long:" + urls_long.toString());
        List<Map<String, String>> ret_maps = Lists.newArrayList();
        List<Map<String, String>> ret_todb = Lists.newArrayList();
        for (String url : urls_long) {
            Map<String, String> item_map = Maps.newHashMap();
            Map<String, String> db_item = Maps.newHashMap();
            Long long_code = null;
            String old_code = sredis.getString(url);
            String code = "";
            String url_decode = URLDecoder.decode(url);
            // Step 1: URL 格式校验 — 非 http 链接直接跳过
            if (Utils.checkHttpUrl(url_decode) == false) {
                slog.info("makeShortUrl invalid url:" + url_decode);
                item_map.put("url_short", "");
                item_map.put("url_long", url_decode);
                item_map.put("type", "0");
                item_map.put("result", "false");
                ret_maps.add(item_map);
                continue;
            }
            // Step 2: Redis 去重 — 一天内相同 URL 返回相同短码
            if (old_code != null) {
                slog.info("makeShortUrl redis dedup hit, url:" + url_decode + " code:" + old_code);
                item_map.put("url_short", getHttpUrlByCode(old_code));
                item_map.put("url_long", url_decode);
                item_map.put("type", "0");
                item_map.put("result", "true");
                ret_maps.add(item_map);
            } else {
                // Step 3: 发号器 — Redis INCR 原子递增获取全局唯一 ID
                try {
                    long_code = sredis.getAndIncr(short_url_index);
                    slog.info("makeShortUrl incr id:" + long_code + " for url:" + url_decode);
                } catch (Exception ee) {
                    slog.error("makeShortUrl get incre index from redis error:" + url);
                    continue;
                }
                // Step 4: 62 进制编码 — 将 Long ID 转换为 6 位短码
                code = Utils.long2H62(long_code);
                slog.info("makeShortUrl id:" + long_code + " -> code:" + code + " url:" + url_decode);

                item_map.put("url_short", getHttpUrlByCode(code));
                item_map.put("url_long", url);
                item_map.put("type", "0");
                item_map.put("result", "true");

                db_item.put("code", code);
                db_item.put("url_long", url);
                ret_todb.add(db_item);
                ret_maps.add(item_map);
            }
            // Step 5: 写入 Redis 缓存（对所有 URL 都执行，包括去重命中的）
            try {
                sredis.addString(code, url_decode, Constants.REDIS_URL_EXP);
                sredis.addString(url, code, Constants.REDIS_URL_SAME_EXP);
            } catch (Exception ee) {
                slog.error("makeShortUrl save to redis error code:" + code + " url:" + url);
            }
        }
        // Step 6: 异步批量落库（PostgreSQL UPSERT）
        if (!ret_todb.isEmpty()) {
            slog.info("makeShortUrl async batch insert to db, count:" + ret_todb.size());
            taskService.submit(() -> {
                saveUrlInfoToDbBatch(ret_todb);
                return 0;
            });
        }
        return ret_maps;
    }

    /**
     * 拼接完整短链接域名前缀 + 短码
     * 例如：http_prefix="s.topzedu.com/" + code="Q2o" → "s.topzedu.com/Q2o"
     */
    public String getHttpUrlByCode(String code) {
        return http_prefix + code;
    }

    /**
     * 异步更新短链信息：Redis 写回 + DB 状态/计数更新
     *
     * 在短码跳转时被异步调用：
     * 1. 回写 Redis（DB 兜底查询后的缓存预热）
     * 2. DB 更新 status='click', frequency+1
     */
    public Boolean updateShortUrlInfo(String code, String org_url) {
        slog.info("updateShortUrlInfo begin:" + code + " org_url:" + org_url);
        try {
            if (org_url != null) {
                sredis.addString(code, org_url, Constants.REDIS_URL_EXP);
                urlsDao.updateUrlStatus(code, "click");
                slog.info("updateShortUrlInfo done:" + code);
            }
        } catch (Exception ee) {
            slog.error("updateShortUrlInfo error code:" + code + " url:" + org_url + " msg:" + ee.getMessage());
        }
        return true;
    }

    /**
     * 异步批量写入 PostgreSQL（UPSERT）
     *
     * 使用 MyBatis foreach + ON CONFLICT DO UPDATE 实现批量插入/更新。
     * 在 makeShortUrl 完成后被异步调用，不影响主流程响应速度。
     */
    public Boolean saveUrlInfoToDbBatch(List<Map<String, String>> urls) throws AppException {
        slog.info("saveUrlInfoToDbBatch begin, count:" + (urls == null ? 0 : urls.size()));
        if (urls == null || urls.size() < 1) {
            return true;
        }
        List<UrlsEntity> entitys = Lists.newArrayList();
        for (Map<String, String> url : urls) {
            UrlsEntity entity = new UrlsEntity();
            entity.setCode(url.get("code"));
            entity.setOrgUrl(url.get("url_long"));
            entitys.add(entity);
        }
        try {
            urlsDao.createUrlsInfoBatch(entitys);
            slog.info("saveUrlInfoToDbBatch success, count:" + entitys.size());
        } catch (Exception ee) {
            slog.error("saveUrlInfoToDbBatch error:" + ee.getMessage());
        }
        return true;
    }

    /**
     * 查询短码的点击次数
     *
     * @param code 6 位短码
     * @return 点击次数，未找到返回 null
     */
    public Integer getClickTimes(String code) throws AppException {
        slog.info("getClickTimes code:" + code);
        return urlsDao.getClickTimes(code);
    }
}
