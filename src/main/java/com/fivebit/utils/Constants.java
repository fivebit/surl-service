package com.fivebit.utils;

/**
 * 系统常量配置
 *
 * 包含鉴权令牌、缓存过期时间、批处理限制、错误码等全局常量。
 */
public class Constants {
    /** 应用默认错误码 */
    public static final int APP_ERROR_STATUS = 5055;

    /** 应用错误码标识 */
    public static final String APP_ERROR_CODE = "0";

    /** 短码最大长度 */
    public static final Integer CODE_LENGTH_MAX = 6;

    /** 批量生成短链的最大数量 */
    public static final Integer ENCODE_URL_BATCH_MAX = 50;

    /** Redis 中短码→URL 映射的过期时间：10 天（秒） */
    public static final Integer REDIS_URL_EXP = 864000;

    /** Redis 中 URL→短码去重缓存的过期时间：1 天（秒）
     *  用于一天内对相同长链接返回相同短码 */
    public static final Integer REDIS_URL_SAME_EXP = 86400;

    /** 当前硬编码的 access_token，生产环境应替换为动态鉴权 */
    public static final String ACCESS_TOKEN= "2.005IvWNGoAN9dD586707c2a90CCEPa";
}
